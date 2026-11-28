package com.eason.worldcup.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

class EspnScheduleUpdaterTest {

    @Test
    void worldCupRequestsEachDayAndContinuesAfterHttp400() throws Exception {
        ZoneId utc = ZoneId.of("UTC");
        LocalDate today = LocalDate.now(utc);
        LocalDate failedDate = today.minusDays(1);
        List<String> requests = new CopyOnWriteArrayList<>();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/worldcup", exchange -> {
            String query = exchange.getRequestURI().getRawQuery();
            requests.add(query);
            respond(exchange, query != null && query.contains(failedDate.toString().replace("-", "")) ? 400 : 200);
        });
        server.start();
        try {
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            EspnScheduleUpdater updater = new EspnScheduleUpdater(new ObjectMapper());
            ReflectionTestUtils.setField(updater, "enabled", true);
            ReflectionTestUtils.setField(updater, "scoreboardUrlTemplate", baseUrl + "/worldcup?dates={start}-{end}");
            ReflectionTestUtils.setField(updater, "timeoutSeconds", 2);
            ReflectionTestUtils.setField(updater, "targetZone", "UTC");
            ReflectionTestUtils.setField(updater, "refreshTargetZone", "UTC");
            ReflectionTestUtils.setField(updater, "daysBack", 1);
            ReflectionTestUtils.setField(updater, "daysForward", 1);

            updater.updateSchedules(new ArrayList<>());

            assertEquals(3, requests.size());
            assertTrue(requests.stream().allMatch(q -> q != null && q.matches("dates=\\d{8}")));
            assertTrue(requests.stream().anyMatch(q -> q.contains(failedDate.toString().replace("-", ""))));
            assertTrue(requests.stream().anyMatch(q -> q.contains(today.toString().replace("-", ""))));
            assertTrue(requests.stream().anyMatch(q -> q.contains(today.plusDays(1).toString().replace("-", ""))));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void championsLeagueRequestsBothFeedsEachDayAndContinuesAfterHttp400() throws Exception {
        ZoneId utc = ZoneId.of("UTC");
        LocalDate today = LocalDate.now(utc);
        LocalDate failedDate = today.minusDays(1);
        List<String> requests = new CopyOnWriteArrayList<>();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/qualifying", exchange -> {
            String query = exchange.getRequestURI().getRawQuery();
            requests.add("/qualifying|" + query);
            respond(exchange, query != null && query.contains(failedDate.toString().replace("-", "")) ? 400 : 200);
        });
        server.createContext("/champions", exchange -> {
            String query = exchange.getRequestURI().getRawQuery();
            requests.add("/champions|" + query);
            respond(exchange, query != null && query.contains(failedDate.toString().replace("-", "")) ? 400 : 200);
        });
        server.start();
        try {
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            EspnScheduleUpdater updater = new EspnScheduleUpdater(new ObjectMapper());
            ReflectionTestUtils.setField(updater, "championsLeagueEnabled", true);
            ReflectionTestUtils.setField(updater, "championsLeagueQualifyingScoreboardUrlTemplate", baseUrl + "/qualifying?dates={start}-{end}");
            ReflectionTestUtils.setField(updater, "championsLeagueScoreboardUrlTemplate", baseUrl + "/champions?dates={start}-{end}");
            ReflectionTestUtils.setField(updater, "championsLeagueTimeoutSeconds", 2);
            ReflectionTestUtils.setField(updater, "championsLeagueTargetZone", "UTC");
            ReflectionTestUtils.setField(updater, "refreshTargetZone", "UTC");
            ReflectionTestUtils.setField(updater, "daysBack", 1);
            ReflectionTestUtils.setField(updater, "daysForward", 1);

            updater.updateChampionsLeagueSchedules(new ArrayList<>());

            assertEquals(6, requests.size());
            assertEquals(3, requests.stream().filter(q -> q.startsWith("/qualifying|")).count());
            assertEquals(3, requests.stream().filter(q -> q.startsWith("/champions|")).count());
            assertTrue(requests.stream().allMatch(q -> q.matches("/(?:qualifying|champions)\\|dates=\\d{8}")));
            assertTrue(requests.stream().anyMatch(q -> q.contains(failedDate.toString().replace("-", ""))));
            assertTrue(requests.stream().anyMatch(q -> q.contains(today.toString().replace("-", ""))));
            assertTrue(requests.stream().anyMatch(q -> q.contains(today.plusDays(1).toString().replace("-", ""))));
        } finally {
            server.stop(0);
        }
    }

    private static void respond(HttpExchange exchange, int status) throws IOException {
        byte[] body = "{\"events\":[]}".getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, body.length);
        try (var output = exchange.getResponseBody()) {
            output.write(body);
        }
    }
}
