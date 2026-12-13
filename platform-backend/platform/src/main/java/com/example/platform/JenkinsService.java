package com.example.platform;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

/** Talks to the Jenkins REST API. The API token never leaves the backend. */
@Service
public class JenkinsService {

    private final RestClient client;
    private final String job;

    public JenkinsService(@Value("${jenkins.url}") String url,
                          @Value("${jenkins.job}") String job,
                          @Value("${jenkins.user}") String user,
                          @Value("${jenkins.token}") String token) {
        this.job = job;
        String basic = Base64.getEncoder()
                .encodeToString((user + ":" + token).getBytes(StandardCharsets.UTF_8));
        this.client = RestClient.builder()
                .baseUrl(url)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Basic " + basic)
                .build();
    }

    public String job() {
        return job;
    }

    /** Starts a parameterised build and returns the Jenkins queue item id. */
    public long trigger(Map<String, String> params) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        params.forEach(form::add);

        URI location = client.post()
                .uri("/job/{job}/buildWithParameters", job)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .toBodilessEntity()
                .getHeaders()
                .getLocation();

        String path = location.getPath().replaceAll("/+$", "");   // /queue/item/12
        return Long.parseLong(path.substring(path.lastIndexOf('/') + 1));
    }

    /** GET a Jenkins JSON endpoint such as /queue/item/12/api/json. */
    public Map<String, Object> get(String path) {
        return client.get()
                .uri(path)
                .retrieve()
                .body(new ParameterizedTypeReference<Map<String, Object>>() {});
    }
}
