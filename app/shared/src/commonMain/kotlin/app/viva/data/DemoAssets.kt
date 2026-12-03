package app.viva.data

import app.viva.demo.DemoTopic
import app.viva.model.VivaJson
import viva.app.shared.generated.resources.Res

/** Bundled demo topics in `composeResources/files/demo` (SPEC 10), in display order. */
val DemoTopicFiles =
    listOf("electric_resistance", "momentum_en", "momentum_vi", "logic_implication_vi", "ptsl_percent_vi")

suspend fun loadDemoTopics(): List<DemoTopic> = DemoTopicFiles.map { name ->
    VivaJson.decodeFromString(DemoTopic.serializer(), Res.readBytes("files/demo/$name.json").decodeToString())
}
