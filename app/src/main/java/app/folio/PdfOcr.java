package app.folio;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutionException;

/** Reads scanned pages on the import worker using the bundled Latin-script model. */
final class PdfOcr implements AutoCloseable {
    static final class Failure extends IOException {
        Failure(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private final File file;
    private PdfRenderer renderer;
    private TextRecognizer recognizer;

    PdfOcr(File file) {
        this.file = file;
    }

    static boolean needsRecognition(String text) {
        // A scanned page may still have an embedded page number or running header.
        return text.codePoints().filter(Character::isLetter).limit(24).count() < 24;
    }

    String supplement(int index, String embedded) throws Failure {
        try {
            if (renderer == null) {
                ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
                try {
                    renderer = new PdfRenderer(descriptor);
                } catch (IOException | RuntimeException e) {
                    descriptor.close();
                    throw e;
                }
            }
            try (PdfRenderer.Page page = renderer.openPage(index)) {
                return supplement(page, embedded);
            }
        } catch (Failure e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new Failure("Could not render PDF page " + (index + 1) + " for text recognition", e);
        }
    }

    String supplement(PdfRenderer.Page page, String embedded) throws Failure {
        float scale = Math.min(2400f / page.getWidth(), 3200f / page.getHeight());
        int width = Math.max(1, Math.round(page.getWidth() * scale));
        int height = Math.max(1, Math.round(page.getHeight() * scale));
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        try {
            bitmap.eraseColor(Color.WHITE);
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            if (recognizer == null) {
                recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            }
            Text result = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)));
            String scanned = readingOrder(result, width);
            return scanned.trim().length() > embedded.trim().length() ? scanned : embedded;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Failure("PDF text recognition interrupted", e);
        } catch (ExecutionException | RuntimeException e) {
            throw new Failure("Could not recognize text on PDF page " + (page.getIndex() + 1), e);
        } finally {
            bitmap.recycle();
        }
    }

    private static String readingOrder(Text result, int width) {
        List<Text.Line> lines = new ArrayList<>();
        for (Text.TextBlock block : result.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                if (line.getBoundingBox() != null) lines.add(line);
            }
        }
        int split = width / 2;
        int left = 0, right = 0, crossing = 0;
        for (Text.Line line : lines) {
            Rect bounds = line.getBoundingBox();
            if (bounds.right <= split) left++;
            else if (bounds.left >= split) right++;
            else crossing++;
        }
        Comparator<Text.Line> topDown = Comparator.comparingInt((Text.Line line) -> line.getBoundingBox().top)
            .thenComparingInt(line -> line.getBoundingBox().left);
        if (left >= 3 && right >= 3 && crossing <= 2) {
            lines.sort(Comparator.comparingInt((Text.Line line) -> line.getBoundingBox().centerX() < split ? 0 : 1)
                .thenComparing(topDown));
        } else {
            lines.sort(topDown);
        }
        if (lines.isEmpty()) return result.getText();
        StringBuilder output = new StringBuilder();
        for (Text.Line line : lines) {
            String text = line.getText();
            boolean heading = Chapters.heading(text);
            if (heading && output.length() > 0) output.append('\n');
            output.append(text).append('\n');
            if (heading) output.append('\n');
        }
        return output.toString();
    }

    @Override
    public void close() {
        try {
            if (recognizer != null) recognizer.close();
        } finally {
            if (renderer != null) renderer.close();
        }
    }
}
