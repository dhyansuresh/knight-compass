package edu.ucf.knightcompass;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.net.Uri;
import android.content.ActivityNotFoundException;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

public class EventDetailActivity extends Activity {
    private Event event;
    private Session session;
    //AA Function for opening the screen
    @Override public void onCreate(Bundle state) {
        super.onCreate(state); setContentView(R.layout.activity_event_detail);
        int requested=getIntent().getIntExtra("event",0);
        int index=requested>=0 && requested<Event.ALL.length ? requested : 0;
        Event e=Event.ALL[index];
        event = e;
        session = new Session(this);
        set(R.id.title,e.title); set(R.id.date,e.date); set(R.id.time,e.time); set(R.id.building,e.building);
        set(R.id.room,e.room); set(R.id.organizer,e.organizer); set(R.id.contact,e.contact); set(R.id.about,e.about);
        set(R.id.badges,e.virtual?"FREE     •     GUESTS WELCOME     •     VIRTUAL":"FREE     •     GUESTS WELCOME     •     IN-PERSON");
        findViewById(R.id.back).setOnClickListener(v -> finish());
        findViewById(R.id.save).setOnClickListener(v -> toggleSave());
        findViewById(R.id.register).setVisibility(e.registrationURL == null ? View.GONE : View.VISIBLE);
        findViewById(R.id.register).setOnClickListener(v -> openRegistration());
        findViewById(R.id.map).setOnClickListener(v -> { if(e.virtual) message("Map and Parking","This event takes place online."); else startActivity(new Intent(this,MapActivity.class).putExtra("event",index)); });
        findViewById(R.id.reviews).setOnClickListener(v -> startActivity(new Intent(this,ReviewsActivity.class).putExtra("event",index)));
    }
    //AA Function for refreshing the saved event state
    @Override protected void onResume() {
        super.onResume();
        updateSave();
    }

    //AA Function for showing the save action
    private void updateSave() {
        boolean saved = session.isLoggedIn() && Repository.get(this).isSaved(session.email(), event.id);
        ((Button)findViewById(R.id.save)).setText(saved ? "Unsave event" : "Save event");
    }

    //AA Function for saving or removing an event
    private void toggleSave() {
        if (!session.isLoggedIn()) {
            Feedback.show(this, "Please log in first");
            return;
        }
        try {
            Repository repository = Repository.get(this);
            boolean saved = repository.isSaved(session.email(), event.id);
            if (saved) repository.unsave(session.email(), event.id);
            else repository.save(session.email(), event.id);
            updateSave();
            Feedback.show(this, saved ? "Event removed from saved events." : "Event saved.");
        } catch (IllegalArgumentException | IllegalStateException error) {
            Feedback.show(this, error.getMessage());
        }
    }

    //AA Function for opening the event registration website
    private void openRegistration() {
        if (event.registrationURL == null) return;
        Uri uri = Uri.parse(event.registrationURL);
        if (!("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme())) || uri.getHost() == null) {
            message("Registration unavailable", "This event has an invalid registration link.");
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException error) {
            message("Registration unavailable", "No browser is available to open this event.");
        }
    }

    //AA Function for displaying an event field
    private void set(int id,String value) { ((TextView)findViewById(id)).setText(value); }
    //AA Function for showing an event message
    private void message(String title,String message) { new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("OK",null).show(); }
}
