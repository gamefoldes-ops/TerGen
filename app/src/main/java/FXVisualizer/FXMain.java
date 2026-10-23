package FXVisualizer;

import javafx.application.Application;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class FXMain extends Application {
    @Override
    public void start(Stage stage) {
        FXWindow canvas = new FXWindow(1000, 700);
        Scene scene = new Scene(new Group(canvas), 1000, 700);
        canvas.widthProperty().bind(scene.widthProperty());
        canvas.heightProperty().bind(scene.heightProperty());

        stage.setTitle("");
        stage.setScene(scene);
        stage.show();
        canvas.requestFocus();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
