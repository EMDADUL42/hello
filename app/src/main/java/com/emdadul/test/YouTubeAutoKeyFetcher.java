package com.emdadul.test;

import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class YouTubeAutoKeyFetcher {
    private static final String TAG = "YouTubeAutoKeyFetcher";
    private static final String YOUTUBE_BASE_URL = "https://www.youtube.com";
    private static final String YOUTUBE_API_URL = "https://www.youtube.com/youtubei/v1/browse";
    private static final String USER_AGENT = "Mozilla/5.0";

    private final OkHttpClient client = new OkHttpClient();
    private String apiKey;
    private String clientVersion;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public interface Callback {
        void onComplete(List<VideoItem> videos);
        void onError(Exception e);
    }

    public void fetchAllVideos(String channelId, Callback callback) {
        executor.execute(() -> {
            List<VideoItem> videoList = new ArrayList<>();
            try {
                fetchApiKeyAndVersion();

                // Convert channel ID to uploads playlist ID
                String uploadsPlaylistId = channelId.startsWith("UC") ?
                        "UU" + channelId.substring(2) : channelId;

                String continuation = null;
                int pageCount = 0;

                // Fetch all videos until no more continuation tokens
                do {
                    Log.d(TAG, "Fetching page " + (++pageCount));
                    continuation = fetchPlaylistPage(uploadsPlaylistId, continuation, videoList);
                    Log.d(TAG, "Loaded " + videoList.size() + " videos so far");
                } while (continuation != null);

                Log.d(TAG, "Finished loading all videos. Total: " + videoList.size());
                callback.onComplete(videoList);
            } catch (Exception e) {
                Log.e(TAG, "Error fetching videos", e);
                callback.onError(e);
            }
        });
    }

    private void fetchApiKeyAndVersion() throws IOException {
        if (apiKey != null && clientVersion != null) {
            return; // Already fetched
        }

        Request request = new Request.Builder()
                .url(YOUTUBE_BASE_URL)
                .header("User-Agent", USER_AGENT)
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("Failed to fetch YouTube page: " + response.code());
            }

            String html = response.body().string();
            apiKey = extractRegexValue(html, "\"INNERTUBE_API_KEY\":\"([^\"]+)\"");
            clientVersion = extractRegexValue(html, "\"clientVersion\":\"([^\"]+)\"");

            if (apiKey == null || clientVersion == null) {
                throw new IOException("Failed to extract API key or client version");
            }

            Log.d(TAG, "API Key: " + apiKey);
            Log.d(TAG, "Client Version: " + clientVersion);
        }
    }

    private String extractRegexValue(String text, String pattern) {
        Matcher matcher = Pattern.compile(pattern).matcher(text);
        return matcher.find() ? matcher.group(1) : null;
    }

    private String fetchPlaylistPage(String playlistId, String continuation,
                                     List<VideoItem> videoList) throws Exception {
        String url = YOUTUBE_API_URL + "?key=" + apiKey;
        JSONObject body = buildRequestBody(playlistId, continuation);

        Request request = new Request.Builder()
                .url(url)
                .post(RequestBody.create(body.toString(), MediaType.parse("application/json")))
                .header("Content-Type", "application/json")
                .header("User-Agent", USER_AGENT)
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("API request failed: " + response.code());
            }

            JSONObject jsonResponse = new JSONObject(response.body().string());
            JSONArray items = extractVideoItems(jsonResponse, continuation);
            String nextContinuation = extractContinuationToken(items);

            // Process all videos in this page
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.getJSONObject(i);
                if (item.has("playlistVideoRenderer")) {
                    VideoItem video = parseVideoItem(item.getJSONObject("playlistVideoRenderer"));
                    if (video != null) {
                        videoList.add(video);
                    }
                }
            }

            return nextContinuation;
        }
    }

    private JSONObject buildRequestBody(String playlistId, String continuation) throws Exception {
        JSONObject context = new JSONObject();
        JSONObject clientObj = new JSONObject();
        clientObj.put("clientName", "WEB");
        clientObj.put("clientVersion", clientVersion);
        clientObj.put("hl", "en");
        clientObj.put("gl", "US");
        context.put("client", clientObj);

        JSONObject body = new JSONObject();
        body.put("context", context);

        if (continuation == null) {
            body.put("browseId", playlistId);
        } else {
            body.put("continuation", continuation);
        }

        return body;
    }

    private JSONArray extractVideoItems(JSONObject json, String continuation) throws Exception {
        if (continuation == null) {
            return json.getJSONObject("contents")
                    .getJSONObject("twoColumnBrowseResultsRenderer")
                    .getJSONArray("tabs")
                    .getJSONObject(0)
                    .getJSONObject("tabRenderer")
                    .getJSONObject("content")
                    .getJSONObject("sectionListRenderer")
                    .getJSONArray("contents")
                    .getJSONObject(0)
                    .getJSONObject("itemSectionRenderer")
                    .getJSONArray("contents")
                    .getJSONObject(0)
                    .getJSONObject("playlistVideoListRenderer")
                    .getJSONArray("contents");
        } else {
            return json.getJSONArray("onResponseReceivedActions")
                    .getJSONObject(0)
                    .getJSONObject("appendContinuationItemsAction")
                    .getJSONArray("continuationItems");
        }
    }

    private VideoItem parseVideoItem(JSONObject vidObj) {
        try {
            String videoId = vidObj.getString("videoId");
            String title = vidObj.getJSONObject("title")
                    .getJSONArray("runs")
                    .getJSONObject(0)
                    .getString("text");

            JSONArray thumbnails = vidObj.getJSONObject("thumbnail")
                    .getJSONArray("thumbnails");
            String thumbUrl = thumbnails.getJSONObject(thumbnails.length() - 1)
                    .getString("url");

            return new VideoItem(videoId, title, thumbUrl);
        } catch (Exception e) {
            Log.w(TAG, "Failed to parse video item", e);
            return null;
        }
    }

    private String extractContinuationToken(JSONArray items) {
        try {
            JSONObject lastItem = items.getJSONObject(items.length() - 1);
            if (lastItem.has("continuationItemRenderer")) {
                return lastItem.getJSONObject("continuationItemRenderer")
                        .getJSONObject("continuationEndpoint")
                        .getJSONObject("continuationCommand")
                        .getString("token");
            }
        } catch (Exception e) {
            Log.w(TAG, "Failed to extract continuation token", e);
        }
        return null;
    }
}