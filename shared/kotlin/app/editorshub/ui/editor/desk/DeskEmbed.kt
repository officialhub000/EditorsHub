package app.editorshub.ui.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import app.editorshub.R
import app.editorshub.editor.EditorState
import app.editorshub.library.ProjectStore
import app.editorshub.library.TemplateStore
import app.editorshub.platform.LocalContext
import app.editorshub.platform.Toast
import app.editorshub.ui.home.EmbedRequest
import app.editorshub.ui.home.embedTemplate
import app.editorshub.ui.home.TemplateEditor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun DeskTemplateEmbed(state: EditorState) {
    val id = EmbedRequest.templateId ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun end() { EmbedRequest.templateId = null; state.engine.setScene(state.scene) }
    DisposableEffect(Unit) { onDispose { EmbedRequest.templateId = null } }
    Box(Modifier.fillMaxSize()) {
        TemplateEditor(id, state.engine, state.settings, onClose = ::end) { template ->
            scope.launch {
                val local = try { withContext(Dispatchers.IO) { TemplateStore(context).localize(template, ProjectStore(context).mediaDir(state.projectId)) } }
                catch (e: java.io.IOException) {
                    Toast.makeText(context, context.getString(R.string.template_add_failed), Toast.LENGTH_LONG).show()
                    return@launch
                }
                state.embedTemplate(local, context.getString(R.string.template))
                end()
            }
        }
    }
}
