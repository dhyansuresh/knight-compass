package edu.ucf.knightcompass;

import android.content.Context;
import android.widget.Toast;

final class Feedback {
    private static Toast current;

    //AA Function for showing the latest feedback message
    static void show(Context context, String message) {
        if (current != null) current.cancel();
        current = Toast.makeText(context.getApplicationContext(), message, Toast.LENGTH_LONG);
        current.show();
    }
}
