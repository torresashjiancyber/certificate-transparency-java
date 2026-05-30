package org.certificatetransparency.ctlog.comm;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.apache.http.HttpEntity;
import org.apache.http.HttpResponse;
import org.apache.http.NameValuePair;
import org.apache.http.client.ResponseHandler;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.client.utils.URLEncodedUtils;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClientBuilder;
import org.apache.http.util.EntityUtils;

/** Simple delegator to HttpClient, so it can be mocked */
public class HttpInvoker {
  private static final int MAX_RESPONSE_SIZE = 16 * 1024 * 1024; // 16 MiB
  private static final RequestConfig REQUEST_CONFIG = RequestConfig.custom()
      .setConnectTimeout(10000)
      .setSocketTimeout(30000)
      .build();

  private static final ResponseHandler<String> BOUNDED_RESPONSE_HANDLER = new ResponseHandler<String>() {
    @Override
    public String handleResponse(HttpResponse response) throws IOException {
      HttpEntity entity = response.getEntity();
      if (entity == null) {
        return "";
      }

      long contentLength = entity.getContentLength();
      if (contentLength > MAX_RESPONSE_SIZE) {
        EntityUtils.consume(entity);
        throw new IOException("Response too large: " + contentLength + " bytes (max " + MAX_RESPONSE_SIZE + ")");
      }

      try (InputStream instream = entity.getContent()) {
        byte[] buffer = new byte[8192];
        int bytesRead;
        long totalRead = 0;
        StringBuilder result = new StringBuilder();

        while ((bytesRead = instream.read(buffer)) != -1) {
          totalRead += bytesRead;
          if (totalRead > MAX_RESPONSE_SIZE) {
            throw new IOException("Response exceeded maximum size of " + MAX_RESPONSE_SIZE + " bytes");
          }
          result.append(new String(buffer, 0, bytesRead, StandardCharsets.UTF_8));
        }

        return result.toString();
      }
    }
  };

  /**
   * Make an HTTP POST method call to the given URL with the provided JSON payload.
   *
   * @param url URL for POST method
   * @param jsonPayload Serialized JSON payload.
   * @return Server's response body.
   */
  public String makePostRequest(String url, String jsonPayload) {
    try (CloseableHttpClient httpClient = HttpClientBuilder.create()
        .setDefaultRequestConfig(REQUEST_CONFIG)
        .build()) {
      HttpPost post = new HttpPost(url);
      post.setEntity(new StringEntity(jsonPayload, "utf-8"));
      post.addHeader("Content-Type", "application/json; charset=utf-8");

      return httpClient.execute(post, BOUNDED_RESPONSE_HANDLER);
    } catch (IOException e) {
      throw new LogCommunicationException("Error making POST request to " + url, e);
    }
  }

  /**
   * Makes an HTTP GET method call to the given URL with the provides parameters.
   *
   * @param url URL for GET method.
   * @return Server's response body.
   */
  public String makeGetRequest(String url) {
    return makeGetRequest(url, null);
  }

  /**
   * Makes an HTTP GET method call to the given URL with the provides parameters.
   *
   * @param url URL for GET method.
   * @param params query parameters.
   * @return Server's response body.
   */
  public String makeGetRequest(String url, List<NameValuePair> params) {
    try (CloseableHttpClient httpClient = HttpClientBuilder.create()
        .setDefaultRequestConfig(REQUEST_CONFIG)
        .build()) {
      String paramsStr = "";
      if (params != null) {
        paramsStr = "?" + URLEncodedUtils.format(params, "UTF-8");
      }
      HttpGet get = new HttpGet(url + paramsStr);
      get.addHeader("Content-Type", "application/json; charset=utf-8");

      return httpClient.execute(get, BOUNDED_RESPONSE_HANDLER);
    } catch (IOException e) {
      throw new LogCommunicationException("Error making GET request to " + url, e);
    }
  }
}
