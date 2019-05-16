package com.mind.api.sdk;

import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.ProtocolException;
import java.net.URL;

import javax.net.ssl.HttpsURLConnection;

public class HttpHepler
{
    private static final int READ_TIMEOUT = 15000;
    private static final int CONNECT_TIMEOUT = 15000;
    private static final String TAG = "mind.HttpHelper";

    static JSONObject doPost(String url, String token, JSONObject request) throws Exception
    {
        Log.d(TAG, "request to " + url + ": " + request.toString());
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setReadTimeout(READ_TIMEOUT);
        connection.setConnectTimeout(CONNECT_TIMEOUT);
        connection.setRequestMethod("POST");
        connection.setDoInput(true);
        connection.setDoOutput(true);
        connection.setRequestProperty("Authorization", "Bearer " + token);
        connection.setRequestProperty("Content-Type", "application/json");

        OutputStream os = connection.getOutputStream();
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(os, "UTF-8"));
        writer.write(request.toString());
        writer.flush();
        writer.close();
        os.close();

        StringBuilder stringBuilder = new StringBuilder();
        int responseCode = connection.getResponseCode();
        if (responseCode == HttpsURLConnection.HTTP_OK)
        {
            String line;
            BufferedReader br = new BufferedReader(new InputStreamReader(connection.getInputStream()));
            while ((line = br.readLine()) != null)
            {
                stringBuilder.append(line);
            }
            String responseString = stringBuilder.toString();
            Log.d(TAG, "response code " + responseCode + ": " + responseString);
            return new JSONObject(responseString);
        }
        else if(responseCode == HttpsURLConnection.HTTP_NO_CONTENT)
        {
            return null;
        }
        else
        {
            Log.e(TAG, "response code " + responseCode);
            throw new Exception("Wrong response code " + responseCode);
        }
    }

    static JSONObject doPatch(String url, String token, JSONObject request) throws Exception
    {
        Log.d(TAG, "request to " + url + ": " + request.toString());
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setReadTimeout(READ_TIMEOUT);
        connection.setConnectTimeout(CONNECT_TIMEOUT);
        connection.setRequestMethod("PATCH");
        connection.setDoInput(true);
        connection.setDoOutput(true);
        connection.setRequestProperty("Authorization", "Bearer " + token);
        connection.setRequestProperty("Content-Type", "application/json");

        OutputStream os = connection.getOutputStream();
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(os, "UTF-8"));
        writer.write(request.toString());
        writer.flush();
        writer.close();
        os.close();

        StringBuilder stringBuilder = new StringBuilder();
        int responseCode = connection.getResponseCode();
        if (responseCode == HttpsURLConnection.HTTP_OK)
        {
            String line;
            BufferedReader br = new BufferedReader(new InputStreamReader(connection.getInputStream()));
            while ((line = br.readLine()) != null)
            {
                stringBuilder.append(line);
            }
            String responseString = stringBuilder.toString();
            Log.d(TAG, "response code " + responseCode + ": " + responseString);
            return new JSONObject(responseString);
        }
        else
        {
            Log.e(TAG, "response code " + responseCode);
            throw new Exception("Wrong response code " + responseCode);
        }
    }

    static JSONObject doGet(String url, String token) throws Exception
    {
        Log.d(TAG, "request to " + url);
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod("GET");
        connection.setReadTimeout(READ_TIMEOUT);
        connection.setConnectTimeout(CONNECT_TIMEOUT);
        connection.setDoInput(true);
        connection.setDoOutput(false);
        connection.setRequestProperty("Authorization", "Bearer " + token);

        StringBuilder stringBuilder = new StringBuilder();
        int responseCode = connection.getResponseCode();
        if (responseCode == HttpsURLConnection.HTTP_OK)
        {
            String line;
            BufferedReader br = new BufferedReader(new InputStreamReader(connection.getInputStream()));
            while ((line = br.readLine()) != null)
            {
                stringBuilder.append(line);
            }
            String responseString = stringBuilder.toString();
            Log.d(TAG, "response code " + responseCode + ": " + responseString);
            return new JSONObject(responseString);
        }
        else
        {
            Log.e(TAG, "response code " + responseCode);
            throw new Exception("Wrong response code " + responseCode);
        }
    }

}
