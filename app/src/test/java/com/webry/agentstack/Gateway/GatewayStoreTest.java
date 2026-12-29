package com.webry.agentstack.Gateway;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class GatewayStoreTest {

    private GatewayStore store;

    @Before
    public void empty() {
        store = GatewayStore.of(RuntimeEnvironment.getApplication());
        store.connect("gw_1", "key", "Shop", "4F 2A 9C", "waiting");
    }

    private String untold() {
        StringBuilder out = new StringBuilder();
        for (GatewayStore.Report r : store.reports()) {
            out.append(r.job).append(':').append(r.step).append(r.reason == null ? "" : "/" + r.reason).append(' ');
        }
        return out.toString().trim();
    }

    @Test
    public void neverStartsTheSameTextTwice() {
        assertTrue(store.begin("job_1", "8801700000001", 1));
        assertFalse(store.begin("job_1", "8801700000001", 1));
        assertEquals("880*****001", store.lines().get(0).number);
    }

    @Test
    public void keepsAReportUntilTheServerHasIt() {
        store.begin("job_1", "8801700000001", 1);
        store.step("job_1", "accepted", null);
        store.part("job_1", 0, "sent", "ok");
        assertEquals("job_1:accepted job_1:sent", untold());
        List<GatewayStore.Report> reports = store.reports();
        store.reported(reports.get(0).id);
        assertEquals("job_1:sent", untold());
        store.reported(reports.get(1).id);
        assertEquals(0, store.unreported());
        store.step("job_1", "sent", null);
        assertEquals("a told step is not told again", 0, store.unreported());
    }

    @Test
    public void aLongTextIsSentOnlyWhenEveryPartIs() {
        store.begin("job_1", "8801700000001", 2);
        store.part("job_1", 0, "sent", "ok");
        store.part("job_1", 0, "sent", "ok");
        assertEquals("", untold());
        store.part("job_1", 1, "sent", "ok");
        assertEquals("job_1:sent", untold());
        store.part("job_1", 0, "delivered", "ok");
        assertEquals("job_1:sent", untold());
        store.part("job_1", 1, "delivered", "ok");
        assertEquals("job_1:sent job_1:delivered", untold());
    }

    @Test
    public void oneFailedPartMakesTheTextFailed() {
        store.begin("job_1", "8801700000001", 2);
        store.part("job_1", 0, "sent", "no_service");
        store.part("job_1", 1, "sent", "ok");
        assertEquals("job_1:failed/no_service", untold());
        assertEquals("failed", store.lines().get(0).step);
    }

    @Test
    public void aDeliveryProblemIsNotCalledDelivered() {
        store.begin("job_1", "8801700000001", 1);
        store.part("job_1", 0, "sent", "ok");
        store.part("job_1", 0, "delivered", "no");
        assertEquals("job_1:sent", untold());
    }

    @Test
    public void forgetsEverythingWhenRemoved() {
        store.begin("job_1", "8801700000001", 1);
        store.step("job_1", "accepted", null);
        store.forget();
        assertFalse(store.connected());
        assertEquals(0, store.unreported());
        assertEquals(0, store.lines().size());
    }
}
