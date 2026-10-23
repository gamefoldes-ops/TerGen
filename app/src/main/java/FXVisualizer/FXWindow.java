package FXVisualizer;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.KeyCode;
import javafx.scene.paint.Color;

public class FXWindow extends Canvas {
    private static final int MAP_SIZE = 16;
    private static final double TILE_WIDTH = 30;
    private static final double TILE_HEIGHT = TILE_WIDTH / 2;
    private static final double BLOCK_HEIGHT = 10;
    private static final String[] HEIGHT_MAP = {
            "1111111111111111",
            "1122211111111111",
            "1233211111122211",
            "1243211111233321",
            "1233211112344432",
            "1122111123445432",
            "1111111234555432",
            "1111112345444321",
            "1111123443333211",
            "1111234432222111",
            "1123443211001111",
            "1234432110001111",
            "1233211111001111",
            "1122111111111111",
            "1111111111222211",
            "1111111111233321"
    };

    private static final Color GRASS = Color.web("#79a848");
    private static final Color SAND = Color.web("#d6bd78");
    private static final Color WATER = Color.web("#4e9db4");

    private double zoom = 1;
    private double panX;
    private double panY;

    public FXWindow(double width, double height) {
        super(width, height);
        setFocusTraversable(true);
        widthProperty().addListener((observable, oldWidth, newWidth) -> render());
        heightProperty().addListener((observable, oldHeight, newHeight) -> render());

        setOnKeyPressed(event -> {
            double movement = 24;
            switch (event.getCode()) {
                case UP, W -> panY += movement;
                case DOWN, S -> panY -= movement;
                case LEFT, A -> panX += movement;
                case RIGHT, D -> panX -= movement;
                default -> {
                    return;
                }
            }
            render();
            event.consume();
        });
        setOnScroll(event -> {
            double oldZoom = zoom;
            zoom = Math.max(0.55, Math.min(2.5, zoom * (event.getDeltaY() > 0 ? 1.1 : 1 / 1.1)));
            double centerX = getWidth() / 2;
            double centerY = getHeight() / 2;
            panX = event.getX() - centerX - (event.getX() - centerX - panX) * zoom / oldZoom;
            panY = event.getY() - centerY - (event.getY() - centerY - panY) * zoom / oldZoom;
            render();
        });
        render();
    }

    private void render() {
        GraphicsContext gc = getGraphicsContext2D();
        double width = getWidth();
        double height = getHeight();

        gc.clearRect(0, 0, width, height);
        double viewportX = width * 0.15;
        double viewportY = height * 0.12;
        double viewportWidth = width * 0.7;
        double viewportHeight = height * 0.76;
        gc.save();
        gc.beginPath();
        gc.rect(viewportX, viewportY, viewportWidth, viewportHeight);
        gc.closePath();
        gc.clip();
        gc.translate(width / 2 + panX, height / 2 - 92.5 + panY);
        gc.scale(zoom, zoom);
        drawMap(gc);
        gc.restore();
    }

    private void drawMap(GraphicsContext gc) {
        for (int diagonal = 0; diagonal < MAP_SIZE * 2 - 1; diagonal++) {
            for (int row = 0; row < MAP_SIZE; row++) {
                int col = diagonal - row;
                if (col >= 0 && col < MAP_SIZE) {
                    drawTile(gc, row, col);
                }
            }
        }
    }

    private void drawTile(GraphicsContext gc, int row, int col) {
        double x = (col - row) * TILE_WIDTH / 2;
        double y = (col + row) * TILE_HEIGHT / 2 - elevation(row, col) * BLOCK_HEIGHT;
        int level = elevation(row, col);
        Color top = surface(row, col);

        double leftLevel = row == MAP_SIZE - 1 ? 0 : elevation(row + 1, col);
        if (level > leftLevel) {
            drawFace(gc,
                    new double[]{x - TILE_WIDTH / 2, x, x, x - TILE_WIDTH / 2},
                    new double[]{y + TILE_HEIGHT / 2, y + TILE_HEIGHT, y + TILE_HEIGHT + (level - leftLevel) * BLOCK_HEIGHT, y + TILE_HEIGHT / 2 + (level - leftLevel) * BLOCK_HEIGHT},
                    sideColor(top, 0.78));
        }

        double rightLevel = col == MAP_SIZE - 1 ? 0 : elevation(row, col + 1);
        if (level > rightLevel) {
            drawFace(gc,
                    new double[]{x, x + TILE_WIDTH / 2, x + TILE_WIDTH / 2, x},
                    new double[]{y + TILE_HEIGHT, y + TILE_HEIGHT / 2, y + TILE_HEIGHT / 2 + (level - rightLevel) * BLOCK_HEIGHT, y + TILE_HEIGHT + (level - rightLevel) * BLOCK_HEIGHT},
                    sideColor(top, 0.62));
        }

        gc.setFill(top);
        gc.setStroke(Color.color(0.12, 0.16, 0.15, 0.32));
        gc.setLineWidth(0.7);
        gc.fillPolygon(
                new double[]{x, x + TILE_WIDTH / 2, x, x - TILE_WIDTH / 2},
                new double[]{y, y + TILE_HEIGHT / 2, y + TILE_HEIGHT, y + TILE_HEIGHT / 2},
                4);
        gc.strokePolygon(
                new double[]{x, x + TILE_WIDTH / 2, x, x - TILE_WIDTH / 2},
                new double[]{y, y + TILE_HEIGHT / 2, y + TILE_HEIGHT, y + TILE_HEIGHT / 2},
                4);

    }

    private void drawFace(GraphicsContext gc, double[] xPoints, double[] yPoints, Color color) {
        gc.setFill(color);
        gc.fillPolygon(xPoints, yPoints, 4);
        gc.setStroke(Color.color(0.08, 0.12, 0.13, 0.3));
        gc.setLineWidth(0.7);
        gc.strokePolygon(xPoints, yPoints, 4);
    }

    private int elevation(int row, int col) {
        return HEIGHT_MAP[row].charAt(col) - '0';
    }

    private Color surface(int row, int col) {
        if (isWater(row, col)) {
            return WATER;
        }
        return GRASS;
    }

    private boolean isWater(int row, int col) {
        return elevation(row, col) == 0;
    }

    private Color sideColor(Color color, double brightness) {
        return color.deriveColor(0, 1, brightness, 1);
    }
}
