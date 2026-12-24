package dawn.desktop.usage

import java.awt.Image
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException

/** 그림을 시스템 클립보드에 복사. 다른 프로그램이 클립보드를 잡고 있으면 아무 일도 하지 않음. */
fun copyToClipboard(image: Image) {
    val content =
        object : Transferable {
            override fun getTransferDataFlavors() = arrayOf(DataFlavor.imageFlavor)

            override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.imageFlavor

            override fun getTransferData(flavor: DataFlavor): Any =
                if (isDataFlavorSupported(flavor)) image else throw UnsupportedFlavorException(flavor)
        }
    try {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(content, null)
    } catch (_: IllegalStateException) {
        return
    }
}
