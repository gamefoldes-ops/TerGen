package FXVisualizer;

import javafx.application.Application;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class FXMain extends Application {
    @Override
    public void start(Stage stage) {
        FXWindow canvas = new FXWindow(640, 480);

        stage.setTitle("FX Visualizer");
        stage.setScene(new Scene(new Group(canvas), 640, 480));
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
