package com.example.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object WorkflowParser {

    fun classifyNode(classType: String, title: String = ""): NodeCategory {
        val lower = "$classType $title".lowercase()
        return when {
            "checkpoint" in lower || "unetloader" in lower || "diffusionmodel" in lower -> NodeCategory.MODEL
            "lora" in lower -> NodeCategory.LORA
            "cliptextencode" in lower || "prompt" in lower -> NodeCategory.PROMPT
            "latent" in lower || "emptylatent" in lower -> NodeCategory.LATENT
            "sampler" in lower -> NodeCategory.SAMPLER
            "vae" in lower -> NodeCategory.VAE
            "saveimage" in lower || "previewimage" in lower -> NodeCategory.OUTPUT
            else -> NodeCategory.UTILITY
        }
    }

    fun inferSlotType(inputName: String, sourceClassType: String = ""): String {
        val key = inputName.lowercase()
        return when {
            "model" in key -> "MODEL"
            "clip" in key -> "CLIP"
            "vae" in key -> "VAE"
            "positive" in key || "negative" in key || "conditioning" in key -> "CONDITIONING"
            "latent" in key || "samples" in key -> "LATENT"
            "image" in key || "pixels" in key -> "IMAGE"
            "control_net" in key -> "CONTROL_NET"
            sourceClassType.contains("Checkpoint", ignoreCase = true) -> "MODEL"
            else -> "DATA"
        }
    }

    fun parseWorkflowJson(
        rawJson: String,
        fallbackName: String = "Imported Workflow",
        existingId: String? = null
    ): Result<WorkflowDocument> = runCatching {
        val root = JSONObject(rawJson.trim())
        // Support wrapped API payload {"prompt": {...}}
        val apiObject = when {
            root.has("prompt") && root.optJSONObject("prompt") != null -> root.getJSONObject("prompt")
            root.has("nodes") && root.optJSONArray("nodes") != null -> {
                return@runCatching parseWebUiWorkflow(root, fallbackName, existingId)
            }
            else -> root
        }

        val parsedNodes = mutableListOf<WorkflowNode>()
        val connections = mutableListOf<NodeConnection>()
        val nodeClassMap = mutableMapOf<String, String>()

        val keys = apiObject.keys().asSequence().toList().sortedBy { it.toIntOrNull() ?: Int.MAX_VALUE }
        for (nodeId in keys) {
            val nodeObj = apiObject.optJSONObject(nodeId) ?: continue
            val classType = nodeObj.optString("class_type", "").ifBlank { continue }
            nodeClassMap[nodeId] = classType
        }

        for (nodeId in keys) {
            val nodeObj = apiObject.optJSONObject(nodeId) ?: continue
            val classType = nodeObj.optString("class_type", "").ifBlank { continue }
            val meta = nodeObj.optJSONObject("_meta")
            val rawTitle = meta?.optString("title", "")?.ifBlank { null } ?: prettifyClassType(classType)
            val inputsObj = nodeObj.optJSONObject("inputs") ?: JSONObject()
            val inputMap = linkedMapOf<String, NodeInputValue>()

            val inputKeys = inputsObj.keys().asSequence().toList()
            for (inKey in inputKeys) {
                val rawVal = inputsObj.opt(inKey) ?: continue
                when (rawVal) {
                    is JSONArray -> {
                        if (rawVal.length() == 2) {
                            val srcId = rawVal.opt(0)?.toString() ?: continue
                            val srcSlot = rawVal.optInt(1, 0)
                            inputMap[inKey] = NodeInputValue.LinkVal(srcId, srcSlot)
                            connections += NodeConnection(
                                fromNodeId = srcId,
                                fromSlotIndex = srcSlot,
                                toNodeId = nodeId,
                                toInputName = inKey,
                                slotType = inferSlotType(inKey, nodeClassMap[srcId].orEmpty())
                            )
                        }
                    }
                    is Boolean -> inputMap[inKey] = NodeInputValue.BoolVal(rawVal)
                    is Int -> inputMap[inKey] = NodeInputValue.IntVal(rawVal.toLong())
                    is Long -> inputMap[inKey] = NodeInputValue.IntVal(rawVal)
                    is Double -> {
                        if (inKey in setOf("seed", "steps", "width", "height", "batch_size", "start_at_step", "end_at_step")) {
                            inputMap[inKey] = NodeInputValue.IntVal(rawVal.toLong())
                        } else {
                            inputMap[inKey] = NodeInputValue.FloatVal(rawVal)
                        }
                    }
                    is String -> inputMap[inKey] = NodeInputValue.StringVal(rawVal)
                }
            }

            parsedNodes += WorkflowNode(
                id = nodeId,
                classType = classType,
                title = rawTitle,
                category = classifyNode(classType, rawTitle),
                gridX = 0f,
                gridY = 0f,
                inputs = inputMap
            )
        }

        require(parsedNodes.isNotEmpty()) {
            "No valid ComfyUI nodes found. Export workflow in API format (Save API Format) or standard ComfyUI JSON."
        }

        val laidOutNodes = autoLayoutNodes(parsedNodes, connections)
        WorkflowDocument(
            id = existingId ?: UUID.randomUUID().toString(),
            name = fallbackName,
            description = "${laidOutNodes.size} nodes • ${connections.size} links",
            nodes = laidOutNodes,
            connections = connections
        )
    }

    private fun parseWebUiWorkflow(
        root: JSONObject,
        fallbackName: String,
        existingId: String?
    ): WorkflowDocument {
        val nodesArr = root.getJSONArray("nodes")
        val linksArr = root.optJSONArray("links") ?: JSONArray()

        // linkId -> (fromNodeId, fromSlot, toNodeId, toSlot, type)
        val linkLookup = mutableMapOf<Int, Pair<String, Int>>()
        val linkTypes = mutableMapOf<Int, String>()
        for (i in 0 until linksArr.length()) {
            val l = linksArr.optJSONArray(i) ?: continue
            if (l.length() >= 5) {
                val linkId = l.optInt(0)
                val fromNode = l.optInt(1).toString()
                val fromSlot = l.optInt(2)
                val slotType = l.optString(5, "DATA")
                linkLookup[linkId] = fromNode to fromSlot
                linkTypes[linkId] = slotType
            }
        }

        val parsedNodes = mutableListOf<WorkflowNode>()
        val connections = mutableListOf<NodeConnection>()

        for (i in 0 until nodesArr.length()) {
            val nObj = nodesArr.optJSONObject(i) ?: continue
            val nodeId = nObj.optInt("id", i + 1).toString()
            val classType = nObj.optString("type", "Node")
            val title = nObj.optString("title", "").ifBlank { prettifyClassType(classType) }
            val posArr = nObj.optJSONArray("pos")
            val x = posArr?.optDouble(0, 0.0)?.toFloat() ?: 0f
            val y = posArr?.optDouble(1, 0.0)?.toFloat() ?: 0f

            val inputMap = linkedMapOf<String, NodeInputValue>()
            val inputsArr = nObj.optJSONArray("inputs")
            if (inputsArr != null) {
                for (j in 0 until inputsArr.length()) {
                    val inDef = inputsArr.optJSONObject(j) ?: continue
                    val inName = inDef.optString("name", "input_$j")
                    val linkId = inDef.optInt("link", -1)
                    if (linkId >= 0) {
                        val source = linkLookup[linkId]
                        if (source != null) {
                            inputMap[inName] = NodeInputValue.LinkVal(source.first, source.second)
                            connections += NodeConnection(
                                fromNodeId = source.first,
                                fromSlotIndex = source.second,
                                toNodeId = nodeId,
                                toInputName = inName,
                                slotType = linkTypes[linkId] ?: inferSlotType(inName)
                            )
                        }
                    }
                }
            }

            val widgets = nObj.optJSONArray("widgets_values")
            if (widgets != null) {
                mapWidgetsForClassType(classType, widgets, inputMap)
            }

            parsedNodes += WorkflowNode(
                id = nodeId,
                classType = classType,
                title = title,
                category = classifyNode(classType, title),
                gridX = x,
                gridY = y,
                inputs = inputMap
            )
        }

        val hasPositions = parsedNodes.any { it.gridX != 0f || it.gridY != 0f }
        val normalized = if (hasPositions) {
            val minX = parsedNodes.minOf { it.gridX }
            val minY = parsedNodes.minOf { it.gridY }
            parsedNodes.map { it.copy(gridX = (it.gridX - minX) * 0.85f + 48f, gridY = (it.gridY - minY) * 0.85f + 48f) }
        } else {
            autoLayoutNodes(parsedNodes, connections)
        }

        return WorkflowDocument(
            id = existingId ?: UUID.randomUUID().toString(),
            name = fallbackName,
            description = "${normalized.size} nodes • ${connections.size} links",
            nodes = normalized,
            connections = connections
        )
    }

    private fun mapWidgetsForClassType(
        classType: String,
        widgets: JSONArray,
        target: MutableMap<String, NodeInputValue>
    ) {
        val names: List<String> = when (classType) {
            "CheckpointLoaderSimple" -> listOf("ckpt_name")
            "CLIPTextEncode" -> listOf("text")
            "EmptyLatentImage" -> listOf("width", "height", "batch_size")
            "KSampler" -> listOf("seed", "_control_after_generate", "steps", "cfg", "sampler_name", "scheduler", "denoise")
            "LoraLoader" -> listOf("lora_name", "strength_model", "strength_clip")
            "SaveImage" -> listOf("filename_prefix")
            "VAELoader" -> listOf("vae_name")
            "LatentUpscale" -> listOf("upscale_method", "width", "height", "crop")
            else -> List(widgets.length()) { idx -> "param_${idx + 1}" }
        }

        for (i in 0 until widgets.length()) {
            val key = names.getOrNull(i) ?: "param_${i + 1}"
            if (key.startsWith("_")) continue
            val value = widgets.opt(i) ?: continue
            when (value) {
                is Boolean -> target[key] = NodeInputValue.BoolVal(value)
                is Int -> target[key] = NodeInputValue.IntVal(value.toLong())
                is Long -> target[key] = NodeInputValue.IntVal(value)
                is Double -> {
                    if (key in setOf("seed", "steps", "width", "height", "batch_size")) {
                        target[key] = NodeInputValue.IntVal(value.toLong())
                    } else {
                        target[key] = NodeInputValue.FloatVal(value)
                    }
                }
                is String -> target[key] = NodeInputValue.StringVal(value)
            }
        }
    }

    fun toComfyApiJson(workflow: WorkflowDocument): JSONObject {
        val root = JSONObject()
        for (node in workflow.nodes) {
            val nodeObj = JSONObject()
            nodeObj.put("class_type", node.classType)
            val inputsObj = JSONObject()
            for ((key, value) in node.inputs) {
                when (value) {
                    is NodeInputValue.StringVal -> inputsObj.put(key, value.value)
                    is NodeInputValue.IntVal -> inputsObj.put(key, value.value)
                    is NodeInputValue.FloatVal -> inputsObj.put(key, value.value)
                    is NodeInputValue.BoolVal -> inputsObj.put(key, value.value)
                    is NodeInputValue.LinkVal -> {
                        val arr = JSONArray()
                        arr.put(value.fromNodeId)
                        arr.put(value.outputIndex)
                        inputsObj.put(key, arr)
                    }
                }
            }
            nodeObj.put("inputs", inputsObj)
            val meta = JSONObject().apply { put("title", node.title) }
            nodeObj.put("_meta", meta)
            root.put(node.id, nodeObj)
        }
        return root
    }

    fun autoLayoutNodes(
        nodes: List<WorkflowNode>,
        connections: List<NodeConnection>
    ): List<WorkflowNode> {
        if (nodes.isEmpty()) return emptyList()
        val depthMap = mutableMapOf<String, Int>()
        nodes.forEach { depthMap[it.id] = 0 }

        repeat(nodes.size) {
            var changed = false
            for (conn in connections) {
                val srcDepth = depthMap[conn.fromNodeId] ?: 0
                val dstDepth = depthMap[conn.toNodeId] ?: 0
                if (dstDepth <= srcDepth) {
                    depthMap[conn.toNodeId] = srcDepth + 1
                    changed = true
                }
            }
            if (!changed) return@repeat
        }

        val columns = nodes.groupBy { depthMap[it.id] ?: 0 }.toSortedMap()
        val colSpacing = 310f
        val rowSpacing = 225f
        val positioned = mutableMapOf<String, Pair<Float, Float>>()

        for ((colIndex, colNodes) in columns) {
            val sorted = colNodes.sortedWith(compareBy({ it.category.sortOrder }, { it.id.toIntOrNull() ?: 0 }))
            sorted.forEachIndexed { rowIndex, node ->
                positioned[node.id] = (48f + colIndex * colSpacing) to (48f + rowIndex * rowSpacing)
            }
        }

        return nodes.map { node ->
            val (x, y) = positioned[node.id] ?: (node.gridX to node.gridY)
            node.copy(gridX = x, gridY = y)
        }
    }

    fun prettifyClassType(classType: String): String {
        return classType
            .replace("Simple", "")
            .replace(Regex("([a-z])([A-Z])"), "$1 $2")
            .replace("CLIP", "CLIP ")
            .replace("VAE", "VAE ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}

object StarterWorkflows {
    fun all(): List<WorkflowDocument> = listOf(
        sdxlTextToImage(),
        loraDetailPipeline(),
        hiresUpscalePipeline()
    )

    fun sdxlTextToImage(): WorkflowDocument {
        val json = """
        {
          "4": {
            "class_type": "CheckpointLoaderSimple",
            "inputs": {
              "ckpt_name": "sd_xl_base_1.0.safetensors"
            },
            "_meta": { "title": "Load Checkpoint" }
          },
          "6": {
            "class_type": "CLIPTextEncode",
            "inputs": {
              "text": "futuristic cobalt observatory overlooking bioluminescent ocean waves at twilight, volumetric god rays, crisp architectural detail, 8k",
              "clip": ["4", 1]
            },
            "_meta": { "title": "Positive Prompt" }
          },
          "7": {
            "class_type": "CLIPTextEncode",
            "inputs": {
              "text": "blurry, watermark, lowres, oversaturated, deformed geometry, text artifacts",
              "clip": ["4", 1]
            },
            "_meta": { "title": "Negative Prompt" }
          },
          "5": {
            "class_type": "EmptyLatentImage",
            "inputs": {
              "width": 1024,
              "height": 1024,
              "batch_size": 1
            },
            "_meta": { "title": "Empty Latent Canvas" }
          },
          "3": {
            "class_type": "KSampler",
            "inputs": {
              "seed": 4829104721,
              "steps": 25,
              "cfg": 7.0,
              "sampler_name": "dpmpp_2m",
              "scheduler": "karras",
              "denoise": 1.0,
              "model": ["4", 0],
              "positive": ["6", 0],
              "negative": ["7", 0],
              "latent_image": ["5", 0]
            },
            "_meta": { "title": "KSampler" }
          },
          "8": {
            "class_type": "VAEDecode",
            "inputs": {
              "samples": ["3", 0],
              "vae": ["4", 2]
            },
            "_meta": { "title": "VAE Decode" }
          },
          "9": {
            "class_type": "SaveImage",
            "inputs": {
              "filename_prefix": "ComfyDeck",
              "images": ["8", 0]
            },
            "_meta": { "title": "Save Image" }
          }
        }
        """.trimIndent()
        return WorkflowParser.parseWorkflowJson(
            rawJson = json,
            fallbackName = "SDXL Text-to-Image",
            existingId = "starter_sdxl_txt2img"
        ).getOrThrow()
    }

    fun loraDetailPipeline(): WorkflowDocument {
        val json = """
        {
          "4": {
            "class_type": "CheckpointLoaderSimple",
            "inputs": {
              "ckpt_name": "juggernautXL_v9.safetensors"
            },
            "_meta": { "title": "Load Checkpoint" }
          },
          "10": {
            "class_type": "LoraLoader",
            "inputs": {
              "lora_name": "add_detail_xl.safetensors",
              "strength_model": 0.75,
              "strength_clip": 0.75,
              "model": ["4", 0],
              "clip": ["4", 1]
            },
            "_meta": { "title": "LoRA Style Loader" }
          },
          "6": {
            "class_type": "CLIPTextEncode",
            "inputs": {
              "text": "editorial portrait in neon blue rain reflections, glass visor, shallow depth of field, medium format photography, cinematic lighting",
              "clip": ["10", 1]
            },
            "_meta": { "title": "Positive Prompt" }
          },
          "7": {
            "class_type": "CLIPTextEncode",
            "inputs": {
              "text": "low quality, noisy, bad anatomy, plastic skin, watermark",
              "clip": ["10", 1]
            },
            "_meta": { "title": "Negative Prompt" }
          },
          "5": {
            "class_type": "EmptyLatentImage",
            "inputs": {
              "width": 832,
              "height": 1216,
              "batch_size": 1
            },
            "_meta": { "title": "Portrait Latent" }
          },
          "3": {
            "class_type": "KSampler",
            "inputs": {
              "seed": 918273645,
              "steps": 28,
              "cfg": 6.5,
              "sampler_name": "dpmpp_2m_sde",
              "scheduler": "karras",
              "denoise": 1.0,
              "model": ["10", 0],
              "positive": ["6", 0],
              "negative": ["7", 0],
              "latent_image": ["5", 0]
            },
            "_meta": { "title": "KSampler" }
          },
          "8": {
            "class_type": "VAEDecode",
            "inputs": {
              "samples": ["3", 0],
              "vae": ["4", 2]
            },
            "_meta": { "title": "VAE Decode" }
          },
          "9": {
            "class_type": "SaveImage",
            "inputs": {
              "filename_prefix": "ComfyDeck_LoRA",
              "images": ["8", 0]
            },
            "_meta": { "title": "Save Image" }
          }
        }
        """.trimIndent()
        return WorkflowParser.parseWorkflowJson(
            rawJson = json,
            fallbackName = "LoRA Portrait Pipeline",
            existingId = "starter_lora_portrait"
        ).getOrThrow()
    }

    fun hiresUpscalePipeline(): WorkflowDocument {
        val json = """
        {
          "4": {
            "class_type": "CheckpointLoaderSimple",
            "inputs": {
              "ckpt_name": "sd_xl_base_1.0.safetensors"
            },
            "_meta": { "title": "Load Checkpoint" }
          },
          "6": {
            "class_type": "CLIPTextEncode",
            "inputs": {
              "text": "isometric miniature sci-fi orbital station cutaway, sapphire blue lighting, crisp bevels, octane render, studio ambient occlusion",
              "clip": ["4", 1]
            },
            "_meta": { "title": "Positive Prompt" }
          },
          "7": {
            "class_type": "CLIPTextEncode",
            "inputs": {
              "text": "blurry, flat lighting, low detail, compression artifacts",
              "clip": ["4", 1]
            },
            "_meta": { "title": "Negative Prompt" }
          },
          "5": {
            "class_type": "EmptyLatentImage",
            "inputs": {
              "width": 768,
              "height": 768,
              "batch_size": 1
            },
            "_meta": { "title": "Base Latent" }
          },
          "3": {
            "class_type": "KSampler",
            "inputs": {
              "seed": 314159265,
              "steps": 20,
              "cfg": 7.0,
              "sampler_name": "euler",
              "scheduler": "normal",
              "denoise": 1.0,
              "model": ["4", 0],
              "positive": ["6", 0],
              "negative": ["7", 0],
              "latent_image": ["5", 0]
            },
            "_meta": { "title": "Base KSampler" }
          },
          "11": {
            "class_type": "LatentUpscale",
            "inputs": {
              "upscale_method": "bislerp",
              "width": 1344,
              "height": 1344,
              "crop": "disabled",
              "samples": ["3", 0]
            },
            "_meta": { "title": "Latent Upscale 1.75x" }
          },
          "12": {
            "class_type": "KSampler",
            "inputs": {
              "seed": 314159266,
              "steps": 14,
              "cfg": 6.0,
              "sampler_name": "dpmpp_2m",
              "scheduler": "karras",
              "denoise": 0.45,
              "model": ["4", 0],
              "positive": ["6", 0],
              "negative": ["7", 0],
              "latent_image": ["11", 0]
            },
            "_meta": { "title": "Hi-Res Refiner Pass" }
          },
          "8": {
            "class_type": "VAEDecode",
            "inputs": {
              "samples": ["12", 0],
              "vae": ["4", 2]
            },
            "_meta": { "title": "VAE Decode" }
          },
          "9": {
            "class_type": "SaveImage",
            "inputs": {
              "filename_prefix": "ComfyDeck_HiRes",
              "images": ["8", 0]
            },
            "_meta": { "title": "Save Image" }
          }
        }
        """.trimIndent()
        return WorkflowParser.parseWorkflowJson(
            rawJson = json,
            fallbackName = "Hi-Res 2-Pass Upscale",
            existingId = "starter_hires_upscale"
        ).getOrThrow()
    }
}
