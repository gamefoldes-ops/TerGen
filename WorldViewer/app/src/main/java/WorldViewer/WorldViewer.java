package WorldViewer;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;

public class WorldViewer extends Application {
    private static final int CHUNK_SIZE = 16;
    private static final Color EMPTY_COLOR = Color.rgb(35, 38, 45);

    private static final int REGION_RANGE = 4;

    @Override
    public void start(Stage stage) {
        BorderPane root = new BorderPane();

        stage.setTitle("World Viewer");
        stage.setScene(new Scene(root, 720, 720));
        stage.show();

        try {
            List<SaveReader.ChunkData> chunks = loadChunks();
            if (chunks.isEmpty()) {
                Label note = new Label(
                        "Не загружено ни одного чанка.\n\n"
                        + "Вариант 1 — указать файл региона:\n"
                        + "  ./gradlew run -Pworld=\"C:/.../region/r.0.0.mca\"\n\n"
                        + "Вариант 2 — положить r.<x>.<z>.mca в\n"
                        + "  app/src/main/resources/\n"
                        + "и восстановить удалённые: git restore app/src/main/resources");
                note.setWrapText(true);
                note.setPadding(new Insets(20));
                root.setCenter(note);
                return;
            }

            ImageView map = new ImageView(drawWorld(chunks));
            map.setSmooth(false);

            ScrollPane scroll = new ScrollPane(new Group(map));
            scroll.setPannable(true);
            scroll.setFitToWidth(false);
            scroll.setFitToHeight(false);
            root.setCenter(scroll);

            scroll.setOnScroll(e -> {
                double factor = e.getDeltaY() > 0 ? 1.2 : 1 / 1.2;
                double next = Math.max(1, Math.min(12, map.getScaleX() * factor));
                map.setScaleX(next);
                map.setScaleY(next);
            });

            scroll.setHvalue(0.5);       
            scroll.setVvalue(0.5);

        } catch (IOException | InvalidPathException e) {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setContentText(e.getMessage());
            alert.showAndWait();
        }
    }

    private List<SaveReader.ChunkData> loadChunks() throws IOException {
        List<String> args = getParameters().getRaw();
        System.out.println("аргументов получено: " + args.size() + " -> " + args);
        if (!args.isEmpty()) {
            Path file = Path.of(args.get(0));
            if (!Files.exists(file)) {
                throw new IOException("Файл региона не найден:\n" + file.toAbsolutePath()
                        + "\n\nЕсли выше видно несколько аргументов вместо одного —"
                        + " путь разрезало по пробелу, запускай через -Pworld=");
            }
            System.out.println("читаю один регион: " + file.toAbsolutePath());
            return SaveReader.readRegion(file);
        }

        System.out.println("аргумента нет -> перебираю ресурсы app/src/main/resources"
                + " в диапазоне r." + (-REGION_RANGE) + "." + (-REGION_RANGE)
                + " .. r." + REGION_RANGE + "." + REGION_RANGE);
        List<SaveReader.ChunkData> chunks = new ArrayList<>();
        List<String> loaded = new ArrayList<>();

        for (int rx = -REGION_RANGE; rx <= REGION_RANGE; rx++) {
            for (int rz = -REGION_RANGE; rz <= REGION_RANGE; rz++) {
                String name = "r." + rx + "." + rz + ".mca";
                try (InputStream region = WorldViewer.class.getResourceAsStream("/" + name)) {
                    if (region == null) {
                        continue;          
                    }
                    List<SaveReader.ChunkData> fromRegion = SaveReader.readRegion(region);
                    chunks.addAll(fromRegion);
                    loaded.add(name + " (" + fromRegion.size() + ")");
                }
            }
        }

        System.out.println("регионов из ресурсов: " + loaded.size() + " " + loaded);
        System.out.println("чанков всего: " + chunks.size());
        return chunks;
    }

    private WritableImage drawWorld(List<SaveReader.ChunkData> chunks) {
        int minChunkX = chunks.stream().mapToInt(chunk -> chunk.cx).min().orElseThrow();
        int maxChunkX = chunks.stream().mapToInt(chunk -> chunk.cx).max().orElseThrow();
        int minChunkZ = chunks.stream().mapToInt(chunk -> chunk.cz).min().orElseThrow();
        int maxChunkZ = chunks.stream().mapToInt(chunk -> chunk.cz).max().orElseThrow();

        int width = (maxChunkX - minChunkX + 1) * CHUNK_SIZE;
        int height = (maxChunkZ - minChunkZ + 1) * CHUNK_SIZE;
        WritableImage image = new WritableImage(width, height);
        PixelWriter pixels = image.getPixelWriter();

        for (int z = 0; z < height; z++) {
            for (int x = 0; x < width; x++) {
                pixels.setColor(x, z, EMPTY_COLOR);
            }
        }

        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (SaveReader.ChunkData chunk : chunks) {
            for (int i = 0; i < chunk.height.length; i++) {
                if ("minecraft:air".equals(chunk.surface[i])) continue;
                minY = Math.min(minY, chunk.height[i]);
                maxY = Math.max(maxY, chunk.height[i]);
            }
        }
        if (minY > maxY) {   
            minY = 0;
            maxY = 0;
        }

        for (SaveReader.ChunkData chunk : chunks) {
            int chunkX = (chunk.cx - minChunkX) * CHUNK_SIZE;
            int chunkZ = (chunk.cz - minChunkZ) * CHUNK_SIZE;

            for (int z = 0; z < CHUNK_SIZE; z++) {
                for (int x = 0; x < CHUNK_SIZE; x++) {
                    int index = z * CHUNK_SIZE + x;
                    String block = chunk.surface[index];
                    if ("minecraft:air".equals(block)) {
                        continue;
                    }

                    double elevation = maxY == minY
                            ? 0.75
                            : (chunk.height[index] - minY) / (double) (maxY - minY);
                    double brightness = 0.35 + elevation * 0.65;
                    Color color = blockColor(block);
                    pixels.setColor(chunkX + x, chunkZ + z, color.deriveColor(
                            0, 1, brightness, 1));
                }
            }
        }

        return image;
    }

    private Color blockColor(String block) {
        if (block.contains("water")) return Color.rgb(55, 116, 190);
        if (block.contains("lava")) return Color.rgb(220, 87, 30);
        if (block.contains("grass") || block.contains("leaves") || block.contains("moss")) {
            return Color.rgb(91, 150, 73);
        }
        if (block.contains("sand") || block.contains("sandstone")) return Color.rgb(211, 190, 126);
        if (block.contains("snow") || block.contains("ice")) return Color.rgb(205, 222, 230);
        if (block.contains("wood") || block.contains("log") || block.contains("planks")) {
            return Color.rgb(140, 103, 65);
        }
        if (block.contains("dirt") || block.contains("mud")) return Color.rgb(126, 87, 59);
        if (block.contains("stone") || block.contains("deepslate") || block.contains("ore")) {
            return Color.rgb(120, 124, 132);
        }

        int hash = block.hashCode();
        double hue = Math.floorMod(hash, 360);
        return Color.hsb(hue, 0.48, 0.78);
    }
}
