package dawn.desktop

import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@OptIn(ExperimentalPathApi::class)
class SingleInstanceTest {
    @Test
    fun `앱 폴더마다 하나만 잠금을 잡고 닫으면 다시 잡는다`() {
        val root = createTempDirectory()
        val folder = root.resolve("app")
        val first = lockInstance(folder)

        assertNotNull(first)
        assertNull(lockInstance(folder))
        first.close()
        assertNotNull(lockInstance(folder)).close()
        root.deleteRecursively()
    }
}
