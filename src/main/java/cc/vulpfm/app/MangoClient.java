package cc.vulpfm.app;

import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** MetaMango account API (current endpoints of metamango.org). The login request body is
 *  encrypted exactly as the site's own client does it (MD5 of the password, then AES-128-CBC
 *  with zero padding). The session token is kept as one string: "access|gateway", where access
 *  goes in the accesstoken header and gateway in the token header. */
final class MangoClient {

    static final String BASE = "https://www.metamango.org/";
    private static final String CAPTCHA_PATH = "api/iot/customer/imageVerificationCode";
    private static final String LOGIN_PATH = "api/iot/customer/login";
    private static final String DEVICE_PATH = "api/chmax/customer/userDevices";
    private static final String DEVICE_ADD_PATH = "api/chmax/customer/userDevice";
    private static final String SERVICE_TIME_PATH = "api/sn/getServiceTime";
    private static final String AUDIO_LIST_PATH = "api/netAudio/getCustomerNetAudioList";
    private static final String AUDIO_ADD_PATH = "api/netAudio/addCustomerNetAudio";
    private static final String AUDIO_EDIT_PATH = "api/netAudio/editCustomerNetAudio";
    private static final String AUDIO_DELETE_PATH = "api/netAudio/deleteCustomerNetAudio";
    private static final String AUDIO_SORT_PATH = "api/netAudio/sortCustomerNetAudio";

    private static final String K1 = "ggwvahm7YWyKetJ1", I1 = "c5IoUSAotB9FoQoo";
    private static final String K2 = "moceand9DfhLZO0z", I2 = "moceanSSFA342442";

    static final class ApiException extends Exception {
        final String code;
        ApiException(String message) { super(message); this.code = ""; }
        ApiException(String message, String code) { super(message); this.code = code == null ? "" : code; }
    }

    private static String code(JSONObject body) { return body == null ? "" : body.optString("code", ""); }

    static final class Device {
        final String id, stbId, iotId, displayName;
        boolean serviceKnown, serviceActive;
        String serviceText = "";
        Device(String id, String stbId, String iotId, String displayName) {
            this.id = id == null ? "" : id;
            this.stbId = stbId;
            this.iotId = iotId;
            this.displayName = displayName;
        }
        String displayName() { return displayName == null || displayName.isEmpty() ? "Receiver" : displayName; }
    }

    static final class ServiceStatus {
        boolean known, active;
        String text = "";
    }

    static final class AudioItem {
        final String id, name, url, showNo;
        AudioItem(String id, String name, String url, String showNo) {
            this.id = id == null ? "" : id;
            this.name = name == null ? "" : name;
            this.url = url == null ? "" : url;
            this.showNo = showNo == null ? "" : showNo;
        }
    }

    static final class Captcha {
        final String uuid;
        final byte[] image;
        Captcha(String uuid, byte[] image) { this.uuid = uuid; this.image = image; }
    }

    private static final class Res { final int status; final String body; Res(int s, String b) { status = s; body = b; } }

    private static String[] split(String token) {
        String t = token == null ? "" : token;
        int p = t.indexOf('|');
        if (p >= 0) return new String[]{t.substring(0, p), t.substring(p + 1)};
        return new String[]{t, t};
    }

    // ---- crypto as the site's own client does it ----

    private static String md5Hex(String s) {
        try {
            byte[] d = MessageDigest.getInstance("MD5").digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder(32);
            for (byte b : d) sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
            return sb.toString();
        } catch (Exception e) { return ""; }
    }

    /** AES-128/CBC/NoPadding, zero padded to a 16-byte multiple, Base64 without line breaks. */
    private static String aesEnc0(String plain, String key, String iv) {
        try {
            byte[] in = plain.getBytes("UTF-8");
            byte[] buf = new byte[((in.length + 15) / 16) * 16];
            System.arraycopy(in, 0, buf, 0, in.length);
            Cipher c = Cipher.getInstance("AES/CBC/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key.getBytes("UTF-8"), "AES"), new IvParameterSpec(iv.getBytes("UTF-8")));
            return Base64.encodeToString(c.doFinal(buf), Base64.NO_WRAP);
        } catch (Exception e) { return ""; }
    }

    private static String aesDec0(String b64, String key, String iv) {
        try {
            Cipher c = Cipher.getInstance("AES/CBC/NoPadding");
            c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key.getBytes("UTF-8"), "AES"), new IvParameterSpec(iv.getBytes("UTF-8")));
            String out = new String(c.doFinal(Base64.decode(b64.trim(), Base64.DEFAULT)), "UTF-8");
            int end = out.length();
            while (end > 0 && out.charAt(end - 1) == '\u0000') end--;
            return out.substring(0, end);
        } catch (Exception e) { return null; }
    }

    /** A body that came back as an AES blob instead of JSON. */
    private static String plain(String body) {
        if (body == null) return "";
        String t = body.trim();
        if (t.startsWith("{") || t.startsWith("[")) return body;
        String[] k = {K2, K1}, iv = {I2, I1};
        for (int n = 0; n < 2; n++) {
            String out = aesDec0(t, k[n], iv[n]);
            if (out != null && (out.trim().startsWith("{") || out.trim().startsWith("["))) return out.trim();
        }
        return body;
    }

    private static String esc(String v) { return v.replace("\\", "\\\\").replace("\"", "\\\""); }

    private static Res request(String method, String path, String token, String contentType, String body) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + path).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(30000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36");
        c.setRequestProperty("Accept", "application/json, text/plain, */*");
        c.setRequestProperty("Accept-Language", "ar,en-US;q=0.9,en;q=0.8");
        c.setRequestProperty("X-Requested-With", "XMLHttpRequest");
        c.setRequestProperty("Origin", "https://www.metamango.org");
        c.setRequestProperty("Referer", "https://www.metamango.org/");
        if (token != null && !token.isEmpty()) {
            String[] t = split(token);
            c.setRequestProperty("accesstoken", t[0]);
            c.setRequestProperty("token", t[1]);
        }
        if (body != null) {
            c.setDoOutput(true);
            if (contentType != null) c.setRequestProperty("Content-Type", contentType);
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            try (OutputStream out = c.getOutputStream()) { out.write(bytes); }
        }
        int status = c.getResponseCode();
        InputStream in = status >= 200 && status < 400 ? c.getInputStream() : c.getErrorStream();
        String text = in == null ? "" : read(in);
        c.disconnect();
        return new Res(status, text);
    }

    private static Res sendWithHeader(String method, String path, String token, String headerName, boolean bearer, JSONObject json) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + path).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(30000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36");
        c.setRequestProperty("Accept", "application/json, text/plain, */*");
        c.setRequestProperty("X-Requested-With", "XMLHttpRequest");
        c.setRequestProperty("Origin", "https://www.metamango.org");
        c.setRequestProperty("Referer", "https://www.metamango.org/");
        if (token != null && !token.isEmpty()) {
            String value = bearer ? ("Bearer " + token) : token;
            c.setRequestProperty(headerName, value);
            if (!"token".equals(headerName) && !"accesstoken".equalsIgnoreCase(headerName)) c.setRequestProperty("token", value);
        }
        if (json != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream out = c.getOutputStream()) { out.write(json.toString().getBytes(StandardCharsets.UTF_8)); }
        }
        int status = c.getResponseCode();
        InputStream in = status >= 200 && status < 400 ? c.getInputStream() : c.getErrorStream();
        String body = in == null ? "" : read(in);
        c.disconnect();
        return new Res(status, body);
    }

    private static String read(InputStream in) throws IOException {
        try (InputStream stream = in; ByteArrayOutputStream buf = new ByteArrayOutputStream()) {
            byte[] b = new byte[8192];
            int n;
            while ((n = stream.read(b)) > 0) buf.write(b, 0, n);
            return buf.toString("UTF-8");
        }
    }

    private static JSONObject parse(String body) {
        try { return new JSONObject(plain(body)); } catch (Exception e) { return null; }
    }

    private static boolean isOk(JSONObject body) {
        if (body == null) return false;
        String code = body.optString("code", "");
        return code.isEmpty() || "0".equals(code) || "200".equals(code) || "success".equalsIgnoreCase(code);
    }

    private static String message(JSONObject body, int status) {
        if (body != null) {
            String msg = body.optString("msg", "");
            if (msg == null || msg.isEmpty() || "null".equals(msg)) msg = body.optString("message", "");
            if (msg != null && !msg.isEmpty() && !"null".equals(msg)) return msg;
            String code = body.optString("code", "");
            if (!code.isEmpty()) return "code " + code;
        }
        return "HTTP " + status;
    }

    private static String cleanCode(String value) {
        return value == null ? "" : value.replaceAll("[^A-Za-z0-9]", "");
    }

    private static String opt(JSONObject o, String... keys) {
        if (o == null) return "";
        for (String k : keys) {
            String v = o.optString(k, "");
            if (v != null && !v.isEmpty() && !"null".equals(v)) return v;
            long n = o.optLong(k, Long.MIN_VALUE);
            if (n != Long.MIN_VALUE) return String.valueOf(n);
        }
        return "";
    }

    static Captcha fetchCaptcha() throws ApiException {
        try {
            Res r = request("GET", CAPTCHA_PATH, null, null, null);
            if (r.status < 200 || r.status >= 300) throw new ApiException("HTTP " + r.status);
            JSONObject body = parse(r.body);
            if (body == null) throw new ApiException("Bad captcha response");
            JSONObject data = body.optJSONObject("data");
            String image = opt(data, "codeImage", "img", "image");
            if (image.isEmpty()) image = opt(body, "codeImage", "img", "image");
            String uuid = opt(data, "codeKey", "uuid", "key");
            if (uuid.isEmpty()) uuid = opt(body, "codeKey", "uuid", "key");
            if (uuid.isEmpty() || image.isEmpty()) throw new ApiException("Bad captcha response");
            String pure = image.contains(",") ? image.substring(image.indexOf(',') + 1) : image;
            pure = pure.replaceAll("\\s+", "");
            byte[] bytes = Base64.decode(pure, Base64.DEFAULT);
            return new Captcha(uuid, bytes);
        } catch (IOException e) {
            throw new ApiException(e.getMessage() == null ? "Network error" : e.getMessage());
        }
    }

    /** Login with the encrypted body the site itself sends: MD5 password then AES-128-CBC. */
    private static String login(String account, String password, String code, String uuid) throws ApiException {
        String encPass = aesEnc0(md5Hex(password.trim()), K1, I1);
        String inner = "{"
                + "\"terminalType\":-1,"
                + "\"username\":\"" + esc(account.trim()) + "\","
                + "\"password\":\"" + encPass + "\","
                + "\"verificationCode\":\"" + esc(cleanCode(code)) + "\","
                + "\"type\":0,"
                + "\"codeKey\":\"" + esc(uuid.trim()) + "\""
                + "}";
        String bodyText = aesEnc0(inner, K1, I1);
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(BASE + LOGIN_PATH).openConnection();
            c.setRequestMethod("POST");
            c.setConnectTimeout(30000);
            c.setReadTimeout(30000);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36");
            c.setRequestProperty("Accept", "application/json, text/plain, */*");
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setRequestProperty("Origin", "https://www.metamango.org");
            c.setRequestProperty("Referer", "https://www.metamango.org/");
            c.setRequestProperty("accesstoken", "");
            c.setRequestProperty("token", "");
            c.setRequestProperty("Cookie", "username=" + account.trim() + "; password=" + password.trim());
            c.setDoOutput(true);
            try (OutputStream out = c.getOutputStream()) { out.write(bodyText.getBytes(StandardCharsets.UTF_8)); }
            int status = c.getResponseCode();
            InputStream in = status >= 200 && status < 400 ? c.getInputStream() : c.getErrorStream();
            String raw = in == null ? "" : read(in);
            c.disconnect();
            JSONObject body = parse(raw);
            if (status < 200 || status >= 300) throw new ApiException(message(body, status), code(body));
            if (body == null) throw new ApiException("Bad login response");
            String codeValue = body.optString("code", "");
            if (!isOk(body)) {
                String m = message(body, status);
                if ("B0006".equals(codeValue)) m = "بيانات الدخول أو الكابتشا غير صحيحة (B0006)";
                throw new ApiException(m, codeValue);
            }
            Object data = body.opt("data");
            String sessionJson = "";
            if (data instanceof JSONObject) {
                sessionJson = data.toString();
            } else if (data instanceof String) {
                String s = ((String) data).trim();
                if (s.startsWith("{")) {
                    sessionJson = s;
                } else {
                    String[] k = {K2, K1}, iv = {I2, I1};
                    for (int n = 0; n < 2 && sessionJson.isEmpty(); n++) {
                        String out = aesDec0(s, k[n], iv[n]);
                        if (out != null && out.trim().startsWith("{")) sessionJson = out.trim();
                    }
                }
            }
            if (sessionJson.isEmpty()) throw new ApiException("No session in response");
            JSONObject sess = new JSONObject(sessionJson);
            String access = opt(sess, "accessToken", "accesstoken", "access_token");
            String gateway = opt(sess, "gatewayToken", "gateway_token", "token");
            if (access.isEmpty()) throw new ApiException("No token in response");
            if (gateway.isEmpty()) gateway = access;
            return access + "|" + gateway;
        } catch (IOException e) {
            throw new ApiException(e.getMessage() == null ? "Network error" : e.getMessage());
        } catch (Exception e) {
            throw new ApiException(e.getMessage() == null ? "Login failed" : e.getMessage());
        }
    }

    /** E-mail account login. */
    static String loginWithPassword(String email, String password, String code, String uuid) throws ApiException {
        return login(email, password, code, uuid);
    }

    /** Phone-number account login (same request, the phone is the username). */
    static String loginWithPhone(String phone, String password, String code, String uuid) throws ApiException {
        return login(phone, password, code, uuid);
    }

    static List<Device> fetchDevices(String token) throws ApiException {
        try {
            Res r = request("GET", DEVICE_PATH, token, null, null);
            JSONObject body = parse(r.body);
            if (r.status == 401) throw new ApiException("Token rejected");
            if (r.status < 200 || r.status >= 300) throw new ApiException(message(body, r.status), code(body));
            if (body != null && !isOk(body)) throw new ApiException(message(body, r.status), code(body));
            List<Device> out = new ArrayList<>();
            JSONArray rows = null;
            if (body != null) {
                Object data = body.opt("data");
                if (data instanceof JSONArray) rows = (JSONArray) data;
                else if (data instanceof JSONObject) {
                    JSONObject d = (JSONObject) data;
                    rows = d.optJSONArray("list");
                    if (rows == null) rows = d.optJSONArray("records");
                    if (rows == null) rows = d.optJSONArray("rows");
                    if (rows == null) rows = d.optJSONArray("devices");
                }
            }
            if (rows != null) {
                for (int i = 0; i < rows.length(); i++) {
                    JSONObject item = rows.optJSONObject(i);
                    if (item == null) continue;
                    String id = opt(item, "id", "userDeviceId", "userdeviceId");
                    String sn = opt(item, "sn", "stbId", "serialNumber", "deviceSn");
                    if (sn.isEmpty()) sn = opt(item, "deviceId", "iotDeviceId", "id");
                    if (sn.isEmpty()) continue;
                    String iot = opt(item, "userIotId", "iotId", "iotDeviceId", "deviceId");
                    String name = opt(item, "name", "deviceName", "devName", "nickName");
                    Device dev = new Device(id, sn, iot, name);
                    // Status/expiry that the device list itself may carry; refined by getServiceTime later.
                    String expiry = opt(item, "expireTime", "endTime", "serviceEndTime", "deadTime", "expireDate");
                    if (!expiry.isEmpty()) {
                        dev.serviceText = expiry;
                        applyExpiry(dev, expiry);
                    }
                    String flag = opt(item, "expired", "isExpired");
                    if (!flag.isEmpty()) {
                        dev.serviceKnown = true;
                        dev.serviceActive = !("true".equalsIgnoreCase(flag) || "1".equals(flag));
                    }
                    out.add(dev);
                }
            }
            return out;
        } catch (IOException e) {
            throw new ApiException(e.getMessage() == null ? "Network error" : e.getMessage());
        }
    }

    static List<Device> fetchDevicesWithHeader(String token, String headerName, boolean bearer) throws ApiException {
        try {
            Res r = sendWithHeader("GET", DEVICE_PATH, token, headerName, bearer, null);
            JSONObject body = parse(r.body);
            if (r.status == 401) throw new ApiException("Token rejected");
            if (r.status < 200 || r.status >= 300) throw new ApiException(message(body, r.status), code(body));
            if (body != null && !isOk(body)) throw new ApiException(message(body, r.status), code(body));
            return fetchDevices(token);
        } catch (IOException e) {
            throw new ApiException(e.getMessage() == null ? "Network error" : e.getMessage());
        }
    }

    private static String enc(String v) {
        try { return URLEncoder.encode(v == null ? "" : v, "UTF-8"); } catch (Exception e) { return v; }
    }

    /** Adds one link: the endpoint takes a form body only (channelName, url, sn, iotId). */
    static boolean addAudio(String token, String sn, String iotId, String name, String url) throws ApiException {
        url = Urls.http(url);
        String form = "channelName=" + enc(name) + "&url=" + enc(url) + "&sn=" + enc(sn) + "&iotId=" + enc(iotId);
        try {
            Res r = request("POST", AUDIO_ADD_PATH, token, "application/x-www-form-urlencoded; charset=utf-8", form);
            if (r.status == 401) throw new ApiException("Token rejected");
            if (r.status < 200 || r.status >= 300) throw new ApiException("HTTP " + r.status);
            JSONObject body = parse(r.body);
            if (body != null && !isOk(body)) throw new ApiException(message(body, r.status), code(body));
            return true;
        } catch (IOException e) {
            throw new ApiException(e.getMessage() == null ? "Network error" : e.getMessage());
        }
    }

    private static void check(Res r) throws ApiException {
        JSONObject body = parse(r.body);
        if (r.status == 401) throw new ApiException("Token rejected");
        if (r.status < 200 || r.status >= 300) throw new ApiException(message(body, r.status), code(body));
        if (body != null && !isOk(body)) throw new ApiException(message(body, r.status), code(body));
    }

    private static void applyExpiry(Device dev, String value) {
        if (value == null) return;
        String v = value.trim();
        if (v.isEmpty() || "null".equalsIgnoreCase(v)) return;
        dev.serviceText = v;
        String[] patterns = {"yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss", "yyyy/MM/dd HH:mm:ss",
                "yyyy-MM-dd HH:mm", "yyyy-MM-dd", "yyyy/MM/dd"};
        for (String pat : patterns) {
            try {
                SimpleDateFormat f = new SimpleDateFormat(pat, Locale.US);
                f.setLenient(true);
                Date d = f.parse(v);
                if (d != null) {
                    dev.serviceKnown = true;
                    dev.serviceActive = d.getTime() > System.currentTimeMillis();
                    return;
                }
            } catch (Exception ignored) { }
        }
        long millis = 0;
        try {
            if (v.matches("\\d{10,}")) {
                long n = Long.parseLong(v);
                millis = n > 100000000000L ? n : n * 1000L;
            }
        } catch (Exception ignored) { }
        if (millis > 0) {
            dev.serviceKnown = true;
            dev.serviceActive = millis > System.currentTimeMillis();
        }
    }

    private static void applyServiceJson(ServiceStatus st, JSONObject d) {
        if (d == null) return;
        String exp = opt(d, "expired", "isExpired");
        if (!exp.isEmpty()) {
            st.known = true;
            st.active = !("true".equalsIgnoreCase(exp) || "1".equals(exp));
        }
        String stt = opt(d, "status", "state", "serviceStatus");
        if (!stt.isEmpty()) {
            String low = stt.toLowerCase(Locale.US);
            if ("1".equals(stt) || "true".equals(low) || "active".equals(low) || "normal".equals(low) || "valid".equals(low)) {
                st.known = true; st.active = true;
            } else if ("0".equals(stt) || "false".equals(low) || "expired".equals(low) || "invalid".equals(low) || "disabled".equals(low)) {
                st.known = true; st.active = false;
            }
        }
        String date = opt(d, "expireTime", "endTime", "serviceEndTime", "deadTime", "expireDate", "validEndTime", "endDate");
        if (!date.isEmpty()) {
            st.text = date;
            Device tmp = new Device("", "", "", "");
            applyExpiry(tmp, date);
            if (tmp.serviceKnown) { st.known = true; st.active = tmp.serviceActive; }
        }
        String days = opt(d, "remainDays", "remainingDays", "days", "surplusDays");
        if (!days.isEmpty()) {
            try {
                int n = (int) Double.parseDouble(days.replaceAll("[^0-9.\\-]", ""));
                st.known = true; st.active = n > 0;
                if (st.text.isEmpty()) st.text = String.valueOf(n);
            } catch (Exception ignored) { }
        }
        if (st.text.isEmpty()) {
            String tm = opt(d, "serviceTime", "time", "expireTimestamp");
            if (!tm.isEmpty()) {
                st.text = tm;
                Device tmp = new Device("", "", "", "");
                applyExpiry(tmp, tm);
                if (tmp.serviceKnown) { st.known = true; st.active = tmp.serviceActive; }
            }
        }
    }

    /** Service validity for one receiver: GET api/sn/getServiceTime?sn=... */
    static ServiceStatus getServiceTime(String token, String sn) throws ApiException {
        try {
            Res r = request("GET", SERVICE_TIME_PATH + "?sn=" + enc(sn), token, null, null);
            if (r.status == 401) throw new ApiException("Token rejected");
            if (r.status < 200 || r.status >= 300) return null;
            JSONObject body = parse(r.body);
            if (body == null || !isOk(body)) return null;
            Object data = body.opt("data");
            ServiceStatus st = new ServiceStatus();
            if (data instanceof JSONObject) {
                applyServiceJson(st, (JSONObject) data);
            } else if (data instanceof JSONArray && ((JSONArray) data).length() > 0) {
                applyServiceJson(st, ((JSONArray) data).optJSONObject(0));
            } else if (data instanceof String) {
                String v = ((String) data).trim();
                if (!v.isEmpty() && !"null".equals(v)) {
                    st.text = v;
                    Device tmp = new Device("", "", "", "");
                    applyExpiry(tmp, v);
                    if (tmp.serviceKnown) { st.known = true; st.active = tmp.serviceActive; }
                }
            } else if (data instanceof Number) {
                String v = String.valueOf(data);
                st.text = v;
                Device tmp = new Device("", "", "", "");
                applyExpiry(tmp, v);
                if (tmp.serviceKnown) { st.known = true; st.active = tmp.serviceActive; }
            }
            if (st.text.isEmpty() && st.known) st.text = "";
            return st;
        } catch (IOException e) {
            return null;
        }
    }

    /** Links a receiver to the account: POST userDevice (form: sn, checkCode, name). */
    static boolean addDevice(String token, String sn, String checkCode, String name) throws ApiException {
        String form = "sn=" + enc(sn) + "&checkCode=" + enc(checkCode == null ? "" : checkCode) + "&name=" + enc(name == null ? "" : name);
        try {
            Res r = request("POST", DEVICE_ADD_PATH, token, "application/x-www-form-urlencoded; charset=utf-8", form);
            check(r);
            return true;
        } catch (IOException e) {
            throw new ApiException(e.getMessage() == null ? "Network error" : e.getMessage());
        }
    }

    /** Unlinks a receiver: DELETE userDevice/{id}. */
    static boolean deleteDevice(String token, String id) throws ApiException {
        try {
            Res r = request("DELETE", DEVICE_ADD_PATH + "/" + enc(id), token, null, null);
            check(r);
            return true;
        } catch (IOException e) {
            throw new ApiException(e.getMessage() == null ? "Network error" : e.getMessage());
        }
    }

    /** Audio channels stored on one receiver. */
    static List<AudioItem> fetchAudioList(String token, String sn) throws ApiException {
        try {
            Res r = request("GET", AUDIO_LIST_PATH + "?page=1&limit=200&channelName=&sn=" + enc(sn), token, null, null);
            JSONObject body = parse(r.body);
            if (r.status == 401) throw new ApiException("Token rejected");
            if (r.status < 200 || r.status >= 300) throw new ApiException(message(body, r.status), code(body));
            if (body != null && !isOk(body)) throw new ApiException(message(body, r.status), code(body));
            List<AudioItem> out = new ArrayList<>();
            JSONArray rows = null;
            if (body != null) {
                Object data = body.opt("data");
                if (data instanceof JSONArray) rows = (JSONArray) data;
                else if (data instanceof JSONObject) {
                    JSONObject d = (JSONObject) data;
                    rows = d.optJSONArray("list");
                    if (rows == null) rows = d.optJSONArray("records");
                    if (rows == null) rows = d.optJSONArray("rows");
                    if (rows == null) rows = d.optJSONArray("audioList");
                }
            }
            if (rows != null) {
                for (int i = 0; i < rows.length(); i++) {
                    JSONObject item = rows.optJSONObject(i);
                    if (item == null) continue;
                    String id = opt(item, "id", "audioId");
                    String name = opt(item, "channelName", "name", "title");
                    String url = Urls.http(opt(item, "url", "audioUrl", "streamUrl"));
                    String showNo = opt(item, "showNo", "sort", "sortNo", "order");
                    out.add(new AudioItem(id, name, url, showNo));
                }
            }
            return out;
        } catch (IOException e) {
            throw new ApiException(e.getMessage() == null ? "Network error" : e.getMessage());
        }
    }

    /** Deletes audio entries: DELETE deleteCustomerNetAudio with JSON {ids:[...], sn}. */
    static boolean deleteAudio(String token, List<String> ids, String sn) throws ApiException {
        try {
            JSONArray arr = new JSONArray();
            for (String id : ids) arr.put(jsonId(id));
            JSONObject payload = new JSONObject();
            payload.put("ids", arr);
            payload.put("sn", sn);
            Res r = request("DELETE", AUDIO_DELETE_PATH, token, "application/json; charset=utf-8", payload.toString());
            check(r);
            return true;
        } catch (IOException e) {
            throw new ApiException(e.getMessage() == null ? "Network error" : e.getMessage());
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(e.getMessage() == null ? "Request failed" : e.getMessage());
        }
    }

    private static Object jsonId(String id) {
        if (id != null && id.matches("-?\\d+")) {
            try { return Long.parseLong(id); } catch (Exception ignored) { }
        }
        return id;
    }

    private static Object jsonNo(String no) {
        if (no != null && no.matches("-?\\d+")) {
            try { return Long.parseLong(no); } catch (Exception ignored) { }
        }
        return no == null ? "" : no;
    }

    /** Swaps the order of two audio entries: POST sortCustomerNetAudio with [{id,showNo},...]. */
    static boolean sortAudio(String token, String idA, String showA, String idB, String showB) throws ApiException {
        try {
            JSONArray arr = new JSONArray();
            JSONObject a = new JSONObject();
            a.put("id", jsonId(idA));
            a.put("showNo", jsonNo(showA));
            JSONObject b = new JSONObject();
            b.put("id", jsonId(idB));
            b.put("showNo", jsonNo(showB));
            arr.put(a);
            arr.put(b);
            Res r = request("POST", AUDIO_SORT_PATH, token, "application/json; charset=utf-8", arr.toString());
            check(r);
            return true;
        } catch (IOException e) {
            throw new ApiException(e.getMessage() == null ? "Network error" : e.getMessage());
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(e.getMessage() == null ? "Request failed" : e.getMessage());
        }
    }

    private static void multipartField(StringBuilder sb, String boundary, String name, String value) {
        sb.append("--").append(boundary).append("\r\n");
        sb.append("Content-Disposition: form-data; name=\"").append(name).append("\"\r\n\r\n");
        sb.append(value == null ? "" : value).append("\r\n");
    }

    /** Edits one audio entry: POST editCustomerNetAudio as multipart (channelName, url, id, sn). */
    static boolean editAudio(String token, String id, String sn, String name, String url) throws ApiException {
        url = Urls.http(url);
        try {
            String boundary = "----FoXFM" + System.currentTimeMillis();
            StringBuilder sb = new StringBuilder();
            multipartField(sb, boundary, "channelName", name);
            multipartField(sb, boundary, "url", url);
            multipartField(sb, boundary, "id", id);
            multipartField(sb, boundary, "sn", sn);
            sb.append("--").append(boundary).append("--\r\n");
            Res r = request("POST", AUDIO_EDIT_PATH, token, "multipart/form-data; boundary=" + boundary, sb.toString());
            check(r);
            return true;
        } catch (IOException e) {
            throw new ApiException(e.getMessage() == null ? "Network error" : e.getMessage());
        }
    }

    static void logout(String token) {
        try { request("POST", "api/iot/customer/logout", token, "application/json; charset=utf-8", "{}"); } catch (Exception ignored) { }
    }

    private MangoClient() { }
}
