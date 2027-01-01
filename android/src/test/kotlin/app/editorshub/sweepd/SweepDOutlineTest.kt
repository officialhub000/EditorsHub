package app.editorshub.sweepd

import app.editorshub.model.Layer
import app.editorshub.model.Scene
import app.editorshub.model.ShapeOutlines
import app.editorshub.model.isShapeTemplate
import app.editorshub.model.withOutlinesFollowing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SweepDOutlineTest {
    @Test fun aFinishedOutlineSurvivesSavingAndStaysAnEditableTemplate() {
        val before = ShapeOutlines.native
        try {
            ShapeOutlines.native = { _, _, _ -> "M0 0L10 0L10 10Z\nM2 2L3 2L3 3Z" }
            val empty = Scene.parse("""<scene title="T" width="100" height="100"></scene>""")
            val added = Scene.parse("""<scene title="T" width="100" height="100"><shape id="1" startTime="0" endTime="999" outlineShape="gear"><property name="teeth" type="float" value="12"/></shape></scene>""")
            val saved = added.withOutlinesFollowing(empty)
            val again = Scene.parse(saved.toXml())
            val layer = again.layers.single()
            assertTrue(layer.node.child("path") != null)
            assertEquals(saved.node.children.single().child("path")!!["d"], layer.node.child("path")!!["d"])
            assertTrue(Layer(layer.node).isShapeTemplate || !app.editorshub.model.ShapeCatalog.isTemplate("gear"))
        } finally {
            ShapeOutlines.native = before
        }
    }
}
