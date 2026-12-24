package dawn.desktop

import java.nio.channels.FileChannel
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption

/**
 * [folder]의 잠금 파일을 잡은 채널. 다른 실행이 잡고 있으면 null.
 *
 * 잠금은 채널을 닫거나 프로세스가 끝나면 해제.
 */
fun lockInstance(folder: Path): FileChannel? {
    Files.createDirectories(folder)
    val channel = FileChannel.open(folder.resolve("app.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE)
    val lock =
        try {
            channel.tryLock()
        } catch (_: OverlappingFileLockException) {
            null
        }
    if (lock != null) return channel
    channel.close()
    return null
}
