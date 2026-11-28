package edu.ucf.knightcompass;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.*;
import android.view.View;
import java.util.Locale;

public class MainActivity extends Activity {
    private boolean weekend;
    private boolean savedOnly;
    private Session session;
    private EditText search;
    //AA Function for opening the screen
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_home);
        session = new Session(this);
        savedOnly = state != null && state.getBoolean("savedOnly");
        weekend=state!=null && state.getBoolean("weekend");
        search=findViewById(R.id.search);
        if(state!=null) search.setText(state.getString("query", ""));
        findViewById(R.id.login).setOnClickListener(v -> {
            if (!session.isLoggedIn()) {
                startActivity(new Intent(this, LoginActivity.class));
                return;
            }
            try {
                session.logout();
                savedOnly = false;
                updateHeader();
                render();
                Feedback.show(this, "You are logged out.");
            } catch (IllegalStateException error) {
                Feedback.show(this, error.getMessage());
            }
        });
        findViewById(R.id.saved).setOnClickListener(v -> {
            if (!session.isLoggedIn()) {
                Feedback.show(this, "Please log in first");
                return;
            }
            savedOnly = true;
            render();
        });
        findViewById(R.id.today).setOnClickListener(v -> { weekend=false; savedOnly=false; render(); });
        findViewById(R.id.weekend).setOnClickListener(v -> { weekend=true; savedOnly=false; render(); });
        search.addTextChangedListener(new TextWatcher() {
            //AA Function for handling the search input callback
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            //AA Function for filtering the event list
            public void onTextChanged(CharSequence s,int start,int before,int count) { render(); }
            //AA Function for completing the search input callback
            public void afterTextChanged(Editable e) {}
        });
        render();
    }
    //AA Function for keeping screen state during rotation
    @Override protected void onSaveInstanceState(Bundle out) {
        out.putBoolean("savedOnly", savedOnly);
        out.putBoolean("weekend",weekend); out.putString("query",search.getText().toString()); super.onSaveInstanceState(out);
    }
    //AA Function for restoring the selected events and search
    @Override protected void onRestoreInstanceState(Bundle state) {
        super.onRestoreInstanceState(state);
        weekend = state.getBoolean("weekend");
        savedOnly = state.getBoolean("savedOnly");
        search.setText(state.getString("query", ""));
        render();
    }

    //AA Function for refreshing the account after navigation
    @Override protected void onResume() {
        super.onResume();
        updateHeader();
        render();
    }

    //AA Function for showing the current user in Home
    private void updateHeader() {
        ((TextView)findViewById(R.id.greeting)).setText(session.isLoggedIn() ? "Hi, " + session.firstName() : "Explore campus with Knight Compass");
        ((Button)findViewById(R.id.login)).setText(session.isLoggedIn() ? "Log out" : "Log in");
    }

    //AA Function for displaying the current events or reviews
    private void render() {
        findViewById(R.id.today).setBackgroundResource(weekend || savedOnly ? R.drawable.tab_off : R.drawable.button_orange);
        findViewById(R.id.weekend).setBackgroundResource(weekend && !savedOnly ? R.drawable.button_orange : R.drawable.tab_off);
        findViewById(R.id.saved).setBackgroundResource(savedOnly ? R.drawable.button_orange : R.drawable.tab_off);
        ((TextView)findViewById(R.id.section_title)).setText(savedOnly ? "SAVED EVENTS" : "UPCOMING EVENTS");
        LinearLayout list=findViewById(R.id.events);
        list.removeAllViews();
        String query=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        Repository repository = Repository.get(this);
        java.util.List<Event> events = savedOnly ? repository.getSavedEvents(session.email()) : repository.getEvents(weekend);
        for(Event event : events) {
            if(!(event.title+" "+event.building+" "+event.organizer).toLowerCase(Locale.ROOT).contains(query)) continue;
            View card=getLayoutInflater().inflate(R.layout.item_event,list,false);
            ((TextView)card.findViewById(R.id.title)).setText(event.title);
            ((TextView)card.findViewById(R.id.date)).setText("▦  "+event.date+" · "+event.time);
            ((TextView)card.findViewById(R.id.location)).setText("⌖  "+event.building+"  ·  "+event.organizer);
            ((TextView)card.findViewById(R.id.badge)).setText(event.virtual?"FREE · VIRTUAL":"FREE");
            final int index=java.util.Arrays.asList(Event.ALL).indexOf(event);
            card.setOnClickListener(v -> startActivity(new Intent(this,EventDetailActivity.class).putExtra("event",index)));
            list.addView(card);
        }
        if(list.getChildCount()==0) { TextView empty=new TextView(this); empty.setText(savedOnly && query.isEmpty() ? "No saved events yet. Open an event and tap Save event." : "No events found. Try another search."); empty.setPadding(12,24,12,24); list.addView(empty); }
    }
}
