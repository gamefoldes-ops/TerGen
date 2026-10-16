package FXVisualizer;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

public class FXWindow extends Canvas {
    public FXWindow(double width, double height) {
        super(width, height);

        GraphicsContext gc = getGraphicsContext2D();
        gc.setFill(Color.LIGHTBLUE);
        gc.fillRect(0, 0, width, height);

        gc.setFill(Color.DARKORANGE);
        gc.fillOval(100, 100, 120, 120);

        gc.setStroke(Color.BLACK);
        gc.strokeLine(0, 0, width, height);
    }
}
