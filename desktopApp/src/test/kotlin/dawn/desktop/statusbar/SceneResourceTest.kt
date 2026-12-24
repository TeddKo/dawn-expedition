package dawn.desktop.statusbar

import dawn.core.statusbar.Activity
import dawn.core.statusbar.sceneOf
import dawn.core.usage.LimitWindow
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertNotNull

class SceneResourceTest {
    @Test
    fun everyScenePictureLoads() {
        val keys =
            Activity.entries.flatMap { activity ->
                (1..120).flatMap { stage -> LimitWindow.entries.map { sceneOf(activity, stage, it) } }
            }
        val fronts = LimitWindow.entries.map { sceneOf(Activity.Retired, 1, it) + "-front" }
        (keys + fronts).toSet().forEach { key ->
            val stream = assertNotNull(javaClass.getResourceAsStream("/scenes/$key.png"), key)
            assertNotNull(stream.use(ImageIO::read), key)
        }
    }
}
