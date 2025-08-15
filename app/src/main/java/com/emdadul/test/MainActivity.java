package com.emdadul.test;

import android.app.AlertDialog;
import android.os.Bundle;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.List;

public class MainActivity extends AppCompatActivity {

    String playlistId = "UCkKDpnzIG29MA--Sh6oOtWg"; // অথবা UU দিয়ে channel uploads
    //UCkKDpnzIG29MA--Sh6oOtWg

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        YouTubeAutoKeyFetcher youTubeAutoKeyFetcher = new YouTubeAutoKeyFetcher();
        youTubeAutoKeyFetcher.fetchAllVideos(playlistId, new YouTubeAutoKeyFetcher.Callback() {
            @Override
            public void onComplete(List<VideoItem> videos) {
                runOnUiThread(() ->
                        Toast.makeText(MainActivity.this, "Loaded: " + videos.size(), Toast.LENGTH_SHORT).show()
                );
            }

            @Override
            public void onError(Exception e) {
                runOnUiThread(() ->
                       //Toast.makeText(MainActivity.this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();


                        new AlertDialog.Builder(MainActivity.this).setMessage(e.toString()).show()
                );
            }
        });
    }
}