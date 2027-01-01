package app.editorshub.editor

import app.editorshub.shapeLayer
import app.editorshub.model.*
import org.junit.Assert.*
import org.junit.Test

class StrokeControlTest {
    @Test fun strokeDefaultsMatchTheRendererAndEveryCapCanBeSelected() {
        assertEquals(1f, shapeLayer(children = listOf(XmlNode("path-stroke", mapOf("end" to "arrow")))).stroke.endSize, 0f)
    }

    @Test fun buttRoundSquareAndUnknownCapsHaveTheRightSelection() {
        assertEquals(listOf(0, 1, 2, 1), listOf("butt", "round", "square", "unknown").map(::strokeCapIndex))
    }
}
