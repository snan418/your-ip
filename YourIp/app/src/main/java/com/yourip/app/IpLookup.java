package com.yourip.app;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.InterruptedIOException;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import javax.net.ssl.HttpsURLConnection;

final class IpLookup {
    private static final String IPWHOIS_ENDPOINT = "https://ipwho.is/?lang=zh-CN"
            + "&fields=ip,success,country,country_code,region,city,connection.isp,connection.org";
    private static final String GEOJS_ENDPOINT = "https://get.geojs.io/v1/ip/geo";
    private static final int TIMEOUT_MS = 4500;
    private static final int MAX_RESPONSE_LENGTH = 16384;
    private static final Pattern IPV4 = Pattern.compile("[0-9]{1,3}(\\.[0-9]{1,3}){3}");
    private static final Pattern IPV6 = Pattern.compile("[0-9a-fA-F:.]{2,45}");
    private static final Set<String> COUNTRY_CODES = new HashSet<>(Arrays.asList(Locale.getISOCountries()));
    private static final Set<String> CHINA_COUNTRY_NAMES = new HashSet<>(Arrays.asList(
            "中国", "中國", "中国大陆", "中國大陸", "中华人民共和国", "中華人民共和國",
            "china", "mainland china", "china mainland", "china (mainland)",
            "people's republic of china", "pr china", "p.r. china"));

    private IpLookup() {
    }

    static Result fetch() throws IOException {
        Result primaryResult = null;
        IOException primaryError = null;
        try {
            primaryResult = parseIpWhois(request(IPWHOIS_ENDPOINT));
            if (!primaryResult.country.isEmpty() && !primaryResult.region.isEmpty()) {
                return primaryResult;
            }
        } catch (IOException error) {
            primaryError = error;
        }

        try {
            String endpoint = primaryResult == null
                    ? GEOJS_ENDPOINT + ".json"
                    : GEOJS_ENDPOINT + "/" + primaryResult.ip + ".json";
            Result fallback = parseGeoJs(request(endpoint));
            if (primaryResult == null || (sameIpAddress(primaryResult.ip, fallback.ip)
                    && fallback.improvesLocation(primaryResult))) {
                return fallback;
            }
        } catch (IOException error) {
            if (primaryResult == null) {
                IOException failure = new IOException("The IP lookup services did not respond.", error);
                if (primaryError != null) {
                    failure.addSuppressed(primaryError);
                }
                throw failure;
            }
        }
        return primaryResult;
    }

    private static boolean sameIpAddress(String first, String second) {
        if (first.equalsIgnoreCase(second)) {
            return true;
        }
        if (!first.contains(":") || !second.contains(":")) {
            return false;
        }
        try {
            // Both strings are validated IPv6 literals, so this comparison does not use DNS.
            return InetAddress.getByName(first).equals(InetAddress.getByName(second));
        } catch (UnknownHostException error) {
            return false;
        }
    }

    private static JSONObject request(String endpoint) throws IOException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedIOException("IP lookup interrupted.");
        }
        HttpsURLConnection connection = (HttpsURLConnection) new URL(endpoint).openConnection();
        connection.setConnectTimeout(TIMEOUT_MS);
        connection.setReadTimeout(TIMEOUT_MS);
        connection.setUseCaches(false);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("Cache-Control", "no-cache, no-store");
        connection.setRequestProperty("User-Agent", "YourIp/1.0");

        try {
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("IP lookup service returned HTTP " + status);
            }
            try (InputStreamReader reader = new InputStreamReader(
                    connection.getInputStream(), StandardCharsets.UTF_8)) {
                StringBuilder response = new StringBuilder();
                char[] buffer = new char[1024];
                int count;
                while ((count = reader.read(buffer)) != -1) {
                    if (response.length() + count > MAX_RESPONSE_LENGTH) {
                        throw new IOException("IP lookup response was too large.");
                    }
                    response.append(buffer, 0, count);
                }
                return new JSONObject(response.toString());
            } catch (JSONException error) {
                throw new IOException("Invalid IP lookup response.", error);
            }
        } finally {
            connection.disconnect();
        }
    }

    static Result parseIpWhois(JSONObject data) throws IOException {
        if (!data.optBoolean("success")) {
            throw new IOException("IPWHOIS.io could not look up the address.");
        }
        JSONObject connection = data.optJSONObject("connection");
        String network = text(connection, "isp");
        if (network.isEmpty()) {
            network = text(connection, "org");
        }
        return new Result(ipAddress(data), text(data, "city"), text(data, "region"),
                countryName(data), "IPWHOIS.io", network);
    }

    static Result parseGeoJs(JSONObject data) throws IOException {
        return new Result(ipAddress(data), text(data, "city"), text(data, "region"),
                countryName(data), "GeoJS", text(data, "organization_name"));
    }

    private static String countryName(JSONObject data) {
        String name = text(data, "country");
        String code = text(data, "country_code").toUpperCase(Locale.ROOT);
        if (!COUNTRY_CODES.contains(code)) {
            code = name.toUpperCase(Locale.ROOT);
        }
        if (code.equals("CN")) {
            return "中国";
        }
        if (COUNTRY_CODES.contains(code)) {
            String localized = new Locale("", code).getDisplayCountry(Locale.SIMPLIFIED_CHINESE);
            if (!localized.isEmpty() && !localized.equalsIgnoreCase(code)) {
                return localized;
            }
        }
        String normalized = name.toLowerCase(Locale.ROOT).replace('\u2019', '\'');
        return CHINA_COUNTRY_NAMES.contains(normalized) ? "中国" : name;
    }

    private static String text(JSONObject data, String key) {
        Object value = data == null ? null : data.opt(key);
        if (!(value instanceof String)) {
            return "";
        }
        String field = ((String) value).trim();
        if (field.equalsIgnoreCase("unknown") || field.equalsIgnoreCase("null")
                || field.equalsIgnoreCase("n/a") || field.equals("-")) {
            return "";
        }
        return field;
    }

    private static String ipAddress(JSONObject data) throws IOException {
        String ip = text(data, "ip");
        if (IPV4.matcher(ip).matches()) {
            for (String octet : ip.split("\\.")) {
                if (Integer.parseInt(octet) > 255) {
                    throw new IOException("Invalid IPv4 address in the lookup response.");
                }
            }
            return ip;
        }
        if (ip.contains(":") && IPV6.matcher(ip).matches()) {
            try {
                // A colon-delimited numeric input is handled without a DNS lookup.
                InetAddress.getByName(ip);
                return ip;
            } catch (UnknownHostException error) {
                throw new IOException("Invalid IPv6 address in the lookup response.", error);
            }
        }
        throw new IOException("The lookup response did not contain an IP address.");
    }

    static final class Result {
        final String ip;
        final String city;
        final String region;
        final String country;
        final String provider;
        final String network;

        Result(String ip, String city, String region, String country, String provider, String network) {
            this.ip = ip;
            this.city = city;
            this.region = region;
            this.country = country;
            this.provider = provider;
            this.network = network;
        }

        boolean hasLocation() {
            return !city.isEmpty() || !region.isEmpty() || !country.isEmpty();
        }

        private boolean improvesLocation(Result previous) {
            return countryRegionCount() > previous.countryRegionCount()
                    || (previous.country.isEmpty() && !country.isEmpty())
                    || (!previous.hasLocation() && hasLocation());
        }

        private int countryRegionCount() {
            return (country.isEmpty() ? 0 : 1) + (region.isEmpty() ? 0 : 1);
        }
    }
}
