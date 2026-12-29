package com.webry.agentstack.Gateway;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;

/** server-values.json was written by the server's own PHP code, so these tests fail when the two sides differ. */
public class ProtocolTest {

    private static final long IN_TIME = 1799999999L;
    private JSONObject server;

    @Before
    public void read() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/server-values.json")) {
            server = new JSONObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private Protocol.Job job(String payload, String signature, String gateway, long now) throws Exception {
        return Protocol.Job.read(payload, signature, server.getString("server_key"), gateway, now);
    }

    @Test
    public void acceptsAJobTheServerSigned() throws Exception {
        Protocol.Job job = job(server.getString("payload"), server.getString("signature"), "gw_test1", IN_TIME);
        assertNull(job.refused);
        assertEquals("job_test1", job.id);
        assertEquals("8801700000001", job.number);
        assertEquals("আপনার code 123456 / \"ok\"", job.text);
        assertEquals(1, job.slot);
    }

    @Test
    public void refusesAChangedNumberOrText() throws Exception {
        String payload = server.getString("payload"), signature = server.getString("signature");
        assertEquals("bad_signature", job(payload.replace("8801700000001", "8801700000002"), signature, "gw_test1", IN_TIME).refused);
        assertEquals("bad_signature", job(payload.replace("123456", "123457"), signature, "gw_test1", IN_TIME).refused);
        assertEquals("bad_signature", job(payload, "", "gw_test1", IN_TIME).refused);
        assertEquals("bad_signature", job(payload, "not base64!", "gw_test1", IN_TIME).refused);
    }

    @Test
    public void refusesAJobForAnotherPhone() throws Exception {
        assertEquals("bad_signature", job(server.getString("payload"), server.getString("signature"), "gw_other", IN_TIME).refused);
    }

    @Test
    public void refusesALateJob() throws Exception {
        assertEquals("expired", job(server.getString("payload"), server.getString("signature"), "gw_test1", 1800000000L).refused);
    }

    @Test
    public void refusesAJobSignedByAnotherKey() throws Exception {
        KeyPairGenerator maker = KeyPairGenerator.getInstance("EC");
        maker.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair pair = maker.generateKeyPair();
        Signature signature = Signature.getInstance("SHA256withECDSA");
        signature.initSign(pair.getPrivate());
        String payload = server.getString("payload");
        signature.update(("AGENSTACK-JOB-1\n" + payload).getBytes(StandardCharsets.UTF_8));
        String signed = Base64.getEncoder().encodeToString(signature.sign());
        assertEquals("bad_signature", job(payload, signed, "gw_test1", IN_TIME).refused);
        assertTrue(Protocol.signedByServer(payload, signed, Base64.getEncoder().encodeToString(pair.getPublic().getEncoded())));
        assertFalse(Protocol.signedByServer(payload, signed, "broken"));
    }

    @Test
    public void ignoresAJobWithoutAUsableId() throws Exception {
        assertNull(job("nonsense", "", "gw_test1", IN_TIME));
        assertNull(job("{\"job\":\"../x\"}", "", "gw_test1", IN_TIME));
    }

    @Test
    public void signsTheSameRequestTextAsTheServerChecks() throws Exception {
        assertEquals(server.getString("request_text"), new String(Protocol.request("/api/gateway/v1/jobs/job_test1/report",
                1790000000L, "abcdefghijklmnop", server.getString("request_body")), StandardCharsets.UTF_8));
    }

    @Test
    public void showsTheSameFingerprintAsThePanel() throws Exception {
        assertEquals(server.getString("fingerprint"), Protocol.fingerprint(server.getString("phone_key")));
    }

    @Test
    public void readsACodeFromTheQrOrTheKeyboard() {
        assertEquals("ABCD2345", Protocol.code("https://agenstack.space/founder/gateway#code=ABCD2345"));
        assertEquals("ABCD2345", Protocol.code(" abcd-2345 "));
        assertNull(Protocol.code("https://agenstack.example/founder/gateway#code=ABCD2345"));
        assertNull(Protocol.code("https://agenstack.space/api/device/connect?api_key=pk_x"));
        assertNull(Protocol.code("ABCD234O"));
        assertNull(Protocol.code("ABCD234"));
        assertNull(Protocol.code(null));
    }

    @Test
    public void hidesTheMiddleOfANumber() {
        assertEquals("880*****001", Protocol.hidden("8801700000001"));
        assertEquals("***", Protocol.hidden("12345"));
    }
}
