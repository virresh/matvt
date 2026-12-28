package io.github.virresh.matvt.helper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.robolectric.RobolectricTestRunner;

import java.util.ArrayList;
import java.util.List;

/**
 * Discovery of the adb port that Android 11+ "Wireless debugging" advertises over mDNS.
 * <p>
 * Discovery is an optimisation, never a requirement: the shell engine keeps using the legacy
 * fixed port unless and until a real port is resolved, so most of what matters here is that
 * every failure path stays quiet and leaves the caller on the default.
 */
@RunWith(RobolectricTestRunner.class)
public class AdbPortResolverTest {

    private NsdManager nsdManager;
    private AdbPortResolver resolver;
    private List<Integer> resolvedPorts;

    @Before
    public void setUp() {
        nsdManager = mock(NsdManager.class);
        resolver = new AdbPortResolver(nsdManager);
        resolvedPorts = new ArrayList<>();
    }

    @Test
    public void theLegacyPortIsTheDocumentedDefault() {
        assertEquals("vendor 'network adb' toggles that predate mDNS still use 5555",
                5555, AdbPortResolver.DEFAULT_PORT);
    }

    @Test
    public void startDiscoveryLooksForTheAdbTlsService() {
        resolver.startDiscovery(this::record);

        verify(nsdManager).discoverServices(
                eq("_adb-tls-connect._tcp"), eq(NsdManager.PROTOCOL_DNS_SD), any());
    }

    @Test
    public void aResolvedServiceReportsItsPort() {
        resolver.startDiscovery(this::record);

        findAndResolveService(41237);

        assertEquals(List.of(41237), resolvedPorts);
    }

    @Test
    public void nothingIsReportedUntilAServiceResolves() {
        resolver.startDiscovery(this::record);

        NsdManager.DiscoveryListener listener = captureDiscoveryListener();
        listener.onDiscoveryStarted("_adb-tls-connect._tcp");

        assertTrue("merely starting discovery says nothing about the port",
                resolvedPorts.isEmpty());
    }

    @Test
    public void aFoundServiceIsAskedToResolve() {
        resolver.startDiscovery(this::record);

        captureDiscoveryListener().onServiceFound(serviceInfo(0));

        verify(nsdManager).resolveService(any(NsdServiceInfo.class), any());
    }

    @Test
    public void aFailedResolveReportsNoPort() {
        resolver.startDiscovery(this::record);
        captureDiscoveryListener().onServiceFound(serviceInfo(0));

        captureResolveListener().onResolveFailed(serviceInfo(0), NsdManager.FAILURE_INTERNAL_ERROR);

        assertTrue("a failed resolve must leave the caller on the default port",
                resolvedPorts.isEmpty());
    }

    @Test
    public void aSecondServiceUpdatesThePort() {
        resolver.startDiscovery(this::record);

        findAndResolveService(41237);
        findAndResolveService(45999);

        assertEquals(List.of(41237, 45999), resolvedPorts);
    }

    @Test
    public void losingAServiceIsNotAnError() {
        resolver.startDiscovery(this::record);
        NsdManager.DiscoveryListener listener = captureDiscoveryListener();

        listener.onServiceLost(serviceInfo(41237));

        assertTrue(resolvedPorts.isEmpty());
    }

    // ------------------------------------------------------------------- idempotency

    @Test
    public void startDiscoveryTwiceRegistersOnlyOneListener() {
        resolver.startDiscovery(this::record);
        resolver.startDiscovery(this::record);

        verify(nsdManager, times(1)).discoverServices(any(), anyInt(), any());
    }

    @Test
    public void aResolverWithNoNsdManagerDoesNothing() {
        // getSystemService can return null; the shell engine must still start.
        AdbPortResolver headless = new AdbPortResolver((NsdManager) null);

        headless.startDiscovery(this::record);
        headless.stopDiscovery();

        assertTrue(resolvedPorts.isEmpty());
    }

    // --------------------------------------------------------------- failure handling

    @Test
    public void aThrowingDiscoverServicesIsSwallowed() {
        // This runs during accessibility service startup, so it must never propagate.
        doThrow(new IllegalArgumentException("no mDNS here"))
                .when(nsdManager).discoverServices(any(), anyInt(), any());

        resolver.startDiscovery(this::record);

        assertTrue(resolvedPorts.isEmpty());
    }

    @Test
    public void discoveryCanBeRetriedAfterAThrowingStart() {
        doThrow(new IllegalArgumentException("no mDNS here"))
                .when(nsdManager).discoverServices(any(), anyInt(), any());
        resolver.startDiscovery(this::record);

        // The failed attempt must not leave a stale listener behind blocking later attempts.
        org.mockito.Mockito.reset(nsdManager);
        resolver.startDiscovery(this::record);

        verify(nsdManager).discoverServices(any(), anyInt(), any());
    }

    @Test
    public void aFailedStartClearsTheListener() {
        resolver.startDiscovery(this::record);
        captureDiscoveryListener().onStartDiscoveryFailed("_adb-tls-connect._tcp",
                NsdManager.FAILURE_INTERNAL_ERROR);

        resolver.startDiscovery(this::record);

        verify(nsdManager, times(2)).discoverServices(any(), anyInt(), any());
    }

    // --------------------------------------------------------------------- stopping

    @Test
    public void stopDiscoveryUnregistersTheListener() {
        resolver.startDiscovery(this::record);
        NsdManager.DiscoveryListener listener = captureDiscoveryListener();

        resolver.stopDiscovery();

        verify(nsdManager).stopServiceDiscovery(listener);
    }

    @Test
    public void stopDiscoveryWithoutStartingIsANoOp() {
        resolver.stopDiscovery();

        verifyNoInteractions(nsdManager);
    }

    @Test
    public void stopDiscoveryTwiceOnlyUnregistersOnce() {
        resolver.startDiscovery(this::record);

        resolver.stopDiscovery();
        resolver.stopDiscovery();

        verify(nsdManager, times(1)).stopServiceDiscovery(any());
    }

    @Test
    public void anAlreadyUnregisteredListenerIsToleratedOnStop() {
        resolver.startDiscovery(this::record);
        doThrow(new IllegalArgumentException("listener not registered"))
                .when(nsdManager).stopServiceDiscovery(any());

        resolver.stopDiscovery();
    }

    @Test
    public void discoveryCanBeRestartedAfterStopping() {
        resolver.startDiscovery(this::record);
        resolver.stopDiscovery();

        resolver.startDiscovery(this::record);

        verify(nsdManager, times(2)).discoverServices(any(), anyInt(), any());
    }

    @Test
    public void stoppingDoesNotReportAPort() {
        resolver.startDiscovery(this::record);
        resolver.stopDiscovery();

        verify(nsdManager, never()).resolveService(any(), any());
        assertTrue(resolvedPorts.isEmpty());
    }

    @Test
    @org.robolectric.annotation.Config(sdk = android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    public void onApi34UsesRegisterServiceInfoCallbackAndUnregistersOnStop() {
        resolver.startDiscovery(this::record);
        captureDiscoveryListener().onServiceFound(serviceInfo(0));

        ArgumentCaptor<NsdManager.ServiceInfoCallback> callbackCaptor =
                ArgumentCaptor.forClass(NsdManager.ServiceInfoCallback.class);
        verify(nsdManager).registerServiceInfoCallback(
                any(NsdServiceInfo.class), any(), callbackCaptor.capture());
        verify(nsdManager, never()).resolveService(any(), any());

        callbackCaptor.getValue().onServiceUpdated(serviceInfo(43210));
        assertEquals(List.of(43210), resolvedPorts);

        resolver.stopDiscovery();
        verify(nsdManager).unregisterServiceInfoCallback(callbackCaptor.getValue());
    }

    // ---------------------------------------------------------------------- helpers

    private void record(int port) {
        resolvedPorts.add(port);
    }

    private void findAndResolveService(int port) {
        captureDiscoveryListener().onServiceFound(serviceInfo(port));
        captureResolveListener().onServiceResolved(serviceInfo(port));
    }

    private NsdManager.DiscoveryListener captureDiscoveryListener() {
        ArgumentCaptor<NsdManager.DiscoveryListener> captor =
                ArgumentCaptor.forClass(NsdManager.DiscoveryListener.class);
        verify(nsdManager, org.mockito.Mockito.atLeastOnce())
                .discoverServices(any(), anyInt(), captor.capture());
        return captor.getValue();
    }

    private NsdManager.ResolveListener captureResolveListener() {
        ArgumentCaptor<NsdManager.ResolveListener> captor =
                ArgumentCaptor.forClass(NsdManager.ResolveListener.class);
        verify(nsdManager, org.mockito.Mockito.atLeastOnce())
                .resolveService(any(NsdServiceInfo.class), captor.capture());
        return captor.getValue();
    }

    private static NsdServiceInfo serviceInfo(int port) {
        NsdServiceInfo info = new NsdServiceInfo();
        info.setServiceName("adb-test-device");
        info.setServiceType("_adb-tls-connect._tcp");
        info.setPort(port);
        return info;
    }
}
