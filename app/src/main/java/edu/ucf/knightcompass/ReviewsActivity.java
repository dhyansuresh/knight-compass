package edu.ucf.knightcompass;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ReviewsActivity extends Activity {
    private int event;
    //AA Function for opening the screen
    @Override public void onCreate(Bundle state) {
        super.onCreate(state); setContentView(R.layout.activity_reviews);
        event=getIntent().getIntExtra("event",0);
        findViewById(R.id.back).setOnClickListener(v -> finish());
        findViewById(R.id.write).setOnClickListener(v -> write());
        render();
    }
    //AA Function for displaying the current events or reviews
    private void render() {
        List<Review> reviews=Review.forEvent(event);
        int total=0;
        for(Review review : reviews) total+=review.rating;
        double average=reviews.isEmpty()?0:(double)total/reviews.size();
        int count=Review.count(event);
        ((TextView)findViewById(R.id.average)).setText(reviews.isEmpty()?"–":String.format(Locale.US,"%.1f",average));
        ((TextView)findViewById(R.id.stars)).setText(Review.stars((int)Math.round(average),Color.WHITE));
        ((TextView)findViewById(R.id.count)).setText(count==0?"No reviews yet":count==1?"1 review":count+" reviews");
        LinearLayout list=findViewById(R.id.reviews);
        list.removeAllViews();
        for(Review review : reviews) {
            View card=getLayoutInflater().inflate(R.layout.item_review,list,false);
            ((TextView)card.findViewById(R.id.author)).setText(review.author);
            ((TextView)card.findViewById(R.id.date)).setText(review.date);
            ((TextView)card.findViewById(R.id.stars)).setText(Review.stars(review.rating,Color.parseColor("#B8BDC8")));
            ((TextView)card.findViewById(R.id.text)).setText(review.text);
            if(review.reply==null) card.findViewById(R.id.reply_box).setVisibility(View.GONE);
            else ((TextView)card.findViewById(R.id.reply)).setText(review.reply);
            card.findViewById(R.id.report).setOnClickListener(v -> report(review));
            list.addView(card);
        }
        if(reviews.isEmpty()) { TextView empty=new TextView(this); empty.setText("Be the first to review this event."); empty.setPadding(12,24,12,24); list.addView(empty); }
    }
    //AA Function for checking login before reporting
    private void report(Review review) {
        if (!requireLogin()) return;
        new AlertDialog.Builder(this).setTitle("Report this review?").setMessage("Report the review by "+review.author+" to the organizer.")
            .setPositiveButton("Report",(d,w) -> Feedback.show(this, "Thanks. This review has been reported."))
            .setNegativeButton("Cancel",null).show();
    }
    //AA Function for requiring a session before review actions
    private boolean requireLogin() {
        if (new Session(this).isLoggedIn()) return true;
        Feedback.show(this, "Please log in first");
        return false;
    }

    //AA Function for checking login before writing a review
    private void write() {
        if (!requireLogin()) return;
        if(Review.alreadyReviewed(event)) { Feedback.show(this, "You've already reviewed this event."); return; }
        View form=getLayoutInflater().inflate(R.layout.dialog_review,null);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Write a Review").setView(form).setPositiveButton("Submit",null).setNegativeButton("Cancel",null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int rating=(int)((RatingBar)form.findViewById(R.id.rating)).getRating();
            String comment=((EditText)form.findViewById(R.id.comment)).getText().toString().trim();
            if(!((CheckBox)form.findViewById(R.id.attended)).isChecked()) { Feedback.show(this, "Mark the event as attended before reviewing."); return; }
            if(rating==0 || comment.isEmpty()) { Feedback.show(this, "Add a star rating and a comment."); return; }
            Review.add(event,new Review(new Session(this).firstName(),new SimpleDateFormat("MMM d, yyyy",Locale.US).format(new Date()),rating,comment,null));
            dialog.dismiss(); render();
        });
    }
}
