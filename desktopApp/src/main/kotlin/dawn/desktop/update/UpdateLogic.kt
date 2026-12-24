package dawn.desktop.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

private const val APP = "DawnExpedition"

/** 릴리스에 함께 올리는 SHA-256 목록의 이름. */
internal const val SUMS = "SHA256SUMS.txt"

/** 설치할 수 있는 새 버전. [file]은 이 컴퓨터에 맞는 설치 파일 이름. */
@Serializable
data class Offer(
    val version: String,
    val file: String,
    val url: String,
    val sumsUrl: String,
)

/** GitHub 릴리스 응답에서 읽는 값. */
@Serializable
internal data class Release(
    @SerialName("tag_name") val tag: String,
    val assets: List<Asset> = emptyList(),
)

@Serializable
internal data class Asset(
    val name: String,
    @SerialName("browser_download_url") val url: String,
)

/** 이 운영체제와 프로세서용 설치 파일 이름의 끝. 배포하지 않는 조합은 null. */
internal fun assetSuffix(
    os: String,
    arch: String,
): String? {
    val arm = arch == "aarch64"
    return when {
        os.startsWith("Mac") -> "-macos-${if (arm) "arm64" else "x64"}.dmg"
        os.startsWith("Windows") && !arm -> "-windows-x64.msi"
        else -> null
    }
}

private val versionShape = Regex("""v?(\d{1,6})\.(\d{1,6})\.(\d{1,6})""")

private fun numbers(version: String): List<Int>? =
    versionShape.matchEntire(version)?.groupValues?.drop(1)?.map {
        it.toInt()
    }

/** [tag]가 [current]보다 새 버전인지 여부. `1.2.3` 모양이 아니면 false. */
internal fun newer(
    tag: String,
    current: String,
): Boolean {
    val next = numbers(tag) ?: return false
    val now = numbers(current) ?: return false
    return next.zip(now).firstOrNull { (a, b) -> a != b }?.let { (a, b) -> a > b } ?: false
}

/**
 * [release]가 [current]보다 새롭고 설치 파일과 합계 파일이 모두 [downloads] 아래에 있으면 그 버전.
 *
 * 파일 이름은 응답이 아니라 버전과 [suffix]로 만듦.
 */
internal fun offerOf(
    release: Release,
    current: String,
    suffix: String,
    downloads: String,
): Offer? {
    if (!newer(release.tag, current)) return null
    val version = release.tag.removePrefix("v")
    val file = "$APP-$version$suffix"

    fun url(name: String) =
        release.assets
            .find { it.name == name }
            ?.url
            ?.takeIf { it.startsWith(downloads) }

    return Offer(version, file, url(file) ?: return null, url(SUMS) ?: return null)
}

/** 저장해 둔 [offer]의 버전, 파일 이름, 주소가 [offerOf]가 만드는 모양인지 여부. */
internal fun trusted(
    offer: Offer,
    suffix: String,
    downloads: String,
): Boolean {
    fun under(
        url: String,
        name: String,
    ) = url.startsWith(downloads) && url.endsWith("/$name") && ".." !in url

    return numbers(offer.version) != null &&
        offer.file == "$APP-${offer.version}$suffix" &&
        under(offer.url, offer.file) &&
        under(offer.sumsUrl, SUMS)
}

/** `sha256sum` 모양의 [sums]에서 [name]의 값. */
internal fun sha256Of(
    sums: String,
    name: String,
): String? =
    sums
        .lineSequence()
        .map { it.trim().split(Regex("""\s+\*?""")) }
        .firstOrNull { it.size == 2 && it[1] == name }
        ?.first()
        ?.lowercase()
