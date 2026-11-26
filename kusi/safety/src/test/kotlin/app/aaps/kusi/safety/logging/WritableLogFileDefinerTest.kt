package app.aaps.kusi.safety.logging

import ch.qos.logback.classic.LoggerContext
import ch.qos.logback.core.joran.util.PropertySetter
import ch.qos.logback.core.util.FileSize
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/** Ported from the kusi 3.4.2.6 build, plus the checks of the retention values in logback.xml. */
class WritableLogFileDefinerTest {

    @TempDir lateinit var dir: File

    private val logbackXml get() = File("../../app/src/main/assets/logback.xml").readText()

    private fun definer(directory: File) = WritableLogFileDefiner().also {
        it.directory = directory.path
        it.fileName = "AndroidAPS.log"
    }

    @Test
    fun `the usual file when it can be written, created if missing`() {
        assertThat(definer(dir).propertyValue).isEqualTo(File(dir, "AndroidAPS.log").path)
        assertThat(File(dir, "AndroidAPS.log").exists()).isTrue()
    }

    @Test
    fun `an existing writable file is kept and not truncated`() {
        File(dir, "AndroidAPS.log").writeText("earlier lines")
        assertThat(definer(dir).propertyValue).isEqualTo(File(dir, "AndroidAPS.log").path)
        assertThat(File(dir, "AndroidAPS.log").readText()).isEqualTo("earlier lines")
    }

    @Test
    fun `a file that can not be written is passed over for the first alternative that can`() {
        File(dir, "AndroidAPS.log").apply { writeText("old"); setWritable(false) }
        File(dir, "AndroidAPS_1.log").apply { writeText("old"); setWritable(false) }

        assertThat(definer(dir).propertyValue).isEqualTo(File(dir, "AndroidAPS_2.log").path)
    }

    @Test
    fun `the directory is created`() {
        val sub = File(dir, "aapsLogs")
        assertThat(definer(sub).propertyValue).isEqualTo(File(sub, "AndroidAPS.log").path)
    }

    @Test
    fun `nothing writable keeps the usual name`() {
        dir.setWritable(false)
        try {
            assertThat(definer(File(dir, "missing")).propertyValue).isEqualTo(File(File(dir, "missing"), "AndroidAPS.log").path)
        } finally {
            dir.setWritable(true)
        }
    }

    /**
     * logback sets the nested elements of `<define>` with its PropertySetter: `<directory>` and
     * `<fileName>` in app/src/main/assets/logback.xml must reach this class.
     */
    @Test
    fun `logback can set directory and fileName as logback xml does`() {
        val xml = logbackXml
        assertThat(xml).contains("class=\"${WritableLogFileDefiner::class.java.name}\"")
        assertThat(xml).contains("<file>\${ACTIVE_LOG_FILE}</file>")

        val definer = WritableLogFileDefiner()
        val setter = PropertySetter(definer).also { it.context = LoggerContext() }
        setter.setProperty("directory", dir.path)
        setter.setProperty("fileName", "AndroidAPS.log")

        assertThat(definer.directory).isEqualTo(dir.path)
        assertThat(definer.propertyValue).isEqualTo(File(dir, "AndroidAPS.log").path)
    }

    /** 7 days of hourly archives and at most 500 MB, as on the kusi 3.4.2.6 build. */
    @Test
    fun `logback xml keeps 7 days of hourly archives and at most 500 MB`() {
        val xml = logbackXml
        assertThat(xml).contains("AndroidAPS._%d{yyyy-MM-dd_HH}.log.zip")
        assertThat(xml).contains("<maxHistory>${7 * 24}</maxHistory>")
        assertThat(xml).contains("<totalSizeCap>500MB</totalSizeCap>")
        // the value must be one logback can read
        assertThat(FileSize.valueOf("500MB").size).isEqualTo(500L * 1024 * 1024)
    }
}
