package io.github.virresh.matvt.helper;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.util.Log;

import androidx.annotation.VisibleForTesting;

/**
 * Since Android 11, "Wireless debugging" no longer binds adbd to the fixed
 * legacy port 5555. Instead it picks a port at random and advertises it via
 * mDNS/NSD as a "_adb-tls-connect._tcp" service, which is how Android Studio
 * discovers it. Older devices (and vendor "network ADB debugging" toggles that
 * predate this) don't advertise anything and still use the static port 5555.
 * <p>
 * This resolver listens for the mDNS record and reports the real port if one
 * is found; callers should keep using DEFAULT_PORT until/unless this fires.
 */
public class AdbPortResolver {
    private static final String TAG = "AdbPortResolver";
    private static final String SERVICE_TYPE = "_adb-tls-connect._tcp";
    public static final int DEFAULT_PORT = 5555;

    public interface PortListener {
        void onPortResolved(int port);
    }

    private final NsdManager nsdManager;
    private NsdManager.DiscoveryListener discoveryListener;

    public AdbPortResolver(Context context) {
        Context appContext = context.getApplicationContext() != null
                ? context.getApplicationContext()
                : context;
        nsdManager = (NsdManager) appContext.getSystemService(Context.NSD_SERVICE);
    }

    @VisibleForTesting
    AdbPortResolver(NsdManager nsdManager) {
        this.nsdManager = nsdManager;
    }

    public void startDiscovery(final PortListener listener) {
        if (nsdManager == null) {
            Log.i(TAG, "NsdManager unavailable, staying on default port " + DEFAULT_PORT);
            return;
        }
        if (discoveryListener != null) {
            // already discovering
            return;
        }

        discoveryListener = new NsdManager.DiscoveryListener() {
            @Override
            public void onDiscoveryStarted(String regType) {
                Log.i(TAG, "Discovery started for " + regType);
            }

            @Override
            public void onServiceFound(NsdServiceInfo service) {
                Log.i(TAG, "Found service: " + service.getServiceName());
                nsdManager.resolveService(service, new NsdManager.ResolveListener() {
                    @Override
                    public void onResolveFailed(NsdServiceInfo serviceInfo, int errorCode) {
                        Log.e(TAG, "Resolve failed for " + serviceInfo.getServiceName() + ", error " + errorCode);
                    }

                    @Override
                    public void onServiceResolved(NsdServiceInfo serviceInfo) {
                        int port = serviceInfo.getPort();
                        Log.i(TAG, "Resolved wireless-debugging adb port: " + port);
                        listener.onPortResolved(port);
                    }
                });
            }

            @Override
            public void onServiceLost(NsdServiceInfo service) {
                Log.i(TAG, "Lost service: " + service.getServiceName());
            }

            @Override
            public void onDiscoveryStopped(String serviceType) {
                Log.i(TAG, "Discovery stopped for " + serviceType);
            }

            @Override
            public void onStartDiscoveryFailed(String serviceType, int errorCode) {
                Log.e(TAG, "Start discovery failed, error " + errorCode + ". Staying on default port " + DEFAULT_PORT);
                discoveryListener = null;
            }

            @Override
            public void onStopDiscoveryFailed(String serviceType, int errorCode) {
                Log.e(TAG, "Stop discovery failed, error " + errorCode);
                discoveryListener = null;
            }
        };

        try {
            nsdManager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener);
        } catch (Exception e) {
            // Discovery is an optimisation, never a requirement: callers stay on DEFAULT_PORT.
            // This must not propagate, as it runs during accessibility service startup.
            discoveryListener = null;
            Log.e(TAG, "Could not start adb port discovery, staying on port " + DEFAULT_PORT, e);
        }
    }

    public void stopDiscovery() {
        if (nsdManager == null || discoveryListener == null) {
            return;
        }
        try {
            nsdManager.stopServiceDiscovery(discoveryListener);
        } catch (IllegalArgumentException e) {
            // listener was already unregistered
        }
        discoveryListener = null;
    }
}
