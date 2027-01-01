package stirling.software.common.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDMetadata;
import org.apache.xmpbox.XMPMetadata;
import org.apache.xmpbox.xml.XmpParsingException;
import org.apache.xmpbox.xml.XmpSerializer;
import org.junit.jupiter.api.Test;

class XmpUtilsTest {

    @Test
    void parsesAPacketUnderTheLimit() throws Exception {
        XMPMetadata source = XMPMetadata.createXMPMetadata();
        source.createAndAddDublinCoreSchema().setTitle("Report");
        ByteArrayOutputStream packet = new ByteArrayOutputStream();
        new XmpSerializer().serialize(source, packet, true);

        try (PDDocument document = new PDDocument()) {
            PDMetadata metadata = new PDMetadata(document);
            metadata.importXMPMetadata(packet.toByteArray());

            XMPMetadata parsed = XmpUtils.parse(metadata, false);

            assertThat(parsed.getDublinCoreSchema().getTitle()).isEqualTo("Report");
        }
    }

    @Test
    void wrapsMalformedPacketsInsteadOfLeakingParserRuntimeExceptions() throws Exception {
        for (String fixture :
                List.of(
                        "description-null.xmp",
                        "array-property-null.xmp",
                        "property-description-null.xmp",
                        "array-property-class-cast.xmp",
                        "packet-end-length4.xmp",
                        "packet-end-length5.xmp")) {
            byte[] packet = readFixture(fixture);
            try (PDDocument document = new PDDocument()) {
                PDMetadata metadata = new PDMetadata(document);
                metadata.importXMPMetadata(packet);
                assertOnlyCheckedFailure(metadata, true, fixture);
                assertOnlyCheckedFailure(metadata, false, fixture);
            }
        }
    }

    private static void assertOnlyCheckedFailure(PDMetadata metadata, boolean strict, String name) {
        try {
            XmpUtils.parse(metadata, strict);
        } catch (IOException | XmpParsingException expected) {
            // malformed packet is rejected through the declared checked contract
        } catch (RuntimeException e) {
            throw new AssertionError(
                    "XmpUtils.parse("
                            + strict
                            + ") leaked "
                            + e.getClass().getName()
                            + " for "
                            + name,
                    e);
        }
    }

    private static byte[] readFixture(String name) {
        try (InputStream in =
                XmpUtilsTest.class.getResourceAsStream(
                        "/stirling/software/common/util/XmpUtilsRegression/" + name)) {
            assertThat(in).as(name).isNotNull();
            return in.readAllBytes();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void refusesAPacketOverTheLimit() throws Exception {
        byte[] oversized =
                ("<!--" + "x".repeat(XmpUtils.MAX_XMP_BYTES) + "-->")
                        .getBytes(StandardCharsets.US_ASCII);

        try (PDDocument document = new PDDocument()) {
            PDMetadata metadata = new PDMetadata(document);
            metadata.importXMPMetadata(oversized);

            assertThatThrownBy(() -> XmpUtils.parse(metadata, false))
                    .isInstanceOf(IOException.class)
                    .hasMessageContaining(String.valueOf(XmpUtils.MAX_XMP_BYTES));
        }
    }
}
