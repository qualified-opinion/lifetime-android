package app.lifetime.ui.components

import app.lifetime.data.PreviewStore
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.Options
import okio.Path.Companion.toOkioPath
import java.io.File

/** Asks Coil for the small preview of a photo or video instead of the full-size file. */
data class MomentPreview(val file: File, val mimeType: String)

object MomentPreviewKeyer : Keyer<MomentPreview> {
    override fun key(data: MomentPreview, options: Options) = keyFor(data.file)

    fun keyFor(original: File) = "preview:${original.path}"
}

/** Reads the preview from [store], or the original when there is none. */
class MomentPreviewFetcher(
    private val data: MomentPreview,
    private val options: Options,
    private val store: PreviewStore,
) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val preview = store.previewFor(data.file, data.mimeType)
        return SourceFetchResult(
            source = ImageSource((preview ?: data.file).toOkioPath(), options.fileSystem),
            mimeType = if (preview != null) "image/jpeg" else data.mimeType,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(private val store: PreviewStore) : Fetcher.Factory<MomentPreview> {
        override fun create(data: MomentPreview, options: Options, imageLoader: ImageLoader): Fetcher =
            MomentPreviewFetcher(data, options, store)
    }
}
