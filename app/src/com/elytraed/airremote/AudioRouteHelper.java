package com.elytraed.airremote;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.MediaRoute2Info;
import android.media.MediaRouter2;
import android.media.MediaRouter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Best-effort media-route preference: Bluetooth first, USB glasses second.
 * Android does not expose a public API for forcing another app's media route;
 * this requests the system route where the platform allows it.
 */
public final class AudioRouteHelper {
    private AudioRouteHelper() { }

    private static boolean isBluetooth(AudioDeviceInfo d) {
        int t = d.getType();
        return t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                || t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                || t == AudioDeviceInfo.TYPE_BLE_HEADSET
                || t == AudioDeviceInfo.TYPE_HEARING_AID;
    }

    private static boolean isUsb(AudioDeviceInfo d) {
        int t = d.getType();
        return t == AudioDeviceInfo.TYPE_USB_HEADSET
                || t == AudioDeviceInfo.TYPE_USB_DEVICE
                || t == AudioDeviceInfo.TYPE_USB_ACCESSORY;
    }

    private static List<String> names(Context c, boolean bluetooth) {
        List<String> result = new ArrayList<>();
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return result;
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            if (bluetooth ? isBluetooth(d) : isUsb(d)) {
                CharSequence name = d.getProductName();
                if (name != null) result.add(name.toString().toLowerCase(Locale.ROOT));
            }
        }
        return result;
    }

    public static String describe(Context c) {
        try {
            MediaRouter2 router = MediaRouter2.getInstance(c);
            MediaRouter2.RoutingController controller = router.getSystemController();
            if (controller != null && !controller.getSelectedRoutes().isEmpty()) {
                MediaRoute2Info selected = controller.getSelectedRoutes().get(0);
                CharSequence name = selected.getName();
                if (name != null && name.length() > 0
                        && !"phone".equalsIgnoreCase(name.toString())) {
                    return name.toString();
                }
            }
        } catch (Exception ignored) { }
        if (!names(c, true).isEmpty()) return "Bluetooth";
        if (!names(c, false).isEmpty()) return "Glasses";
        return "Phone";
    }

    private static List<String> bondedNames() {
        List<String> result = new ArrayList<>();
        try {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter != null) {
                for (BluetoothDevice device : adapter.getBondedDevices()) {
                    String name = device.getName();
                    if (name != null) result.add(name.toLowerCase(Locale.ROOT));
                }
            }
        } catch (Exception ignored) { }
        return result;
    }

    public static void prefer(Context c) {
        try {
            MediaRouter2 router = MediaRouter2.getInstance(c);
            List<String> bonded = bondedNames();
            for (MediaRoute2Info route : router.getRoutes()) {
                String label = String.valueOf(route.getName()).toLowerCase(Locale.ROOT);
                for (String name : bonded) {
                    if (!name.isEmpty() && label.contains(name)) {
                        router.transferTo(route);
                        return;
                    }
                }
                if (label.contains("airpod") || label.contains("bluetooth")
                        || label.contains("headphone") || label.contains("headset")
                        || label.contains("buds")) {
                    router.transferTo(route);
                    return;
                }
            }
        } catch (Exception ignored) { }
        boolean bluetooth = !names(c, true).isEmpty();
        boolean usb = !names(c, false).isEmpty();
        if (!bluetooth && !usb) return;
        List<String> wanted = bluetooth ? names(c, true) : names(c, false);
        try {
            MediaRouter router = (MediaRouter) c.getSystemService(Context.MEDIA_ROUTER_SERVICE);
            if (router == null) return;
            MediaRouter.RouteInfo target = null;
            for (int i = 0; i < router.getRouteCount(); i++) {
                MediaRouter.RouteInfo route = router.getRouteAt(i);
                String label = (String.valueOf(route.getName()) + " "
                        + String.valueOf(route.getDescription())).toLowerCase(Locale.ROOT);
                if (bluetooth) {
                    if (label.contains("bluetooth") || label.contains("a2dp")
                            || label.contains("headphone") || label.contains("headset")
                            || label.contains("buds")) {
                        target = route;
                        break;
                    }
                    for (String name : wanted) {
                        if (!name.isEmpty() && label.contains(name)) { target = route; break; }
                    }
                    if (target != null) break;
                } else if (label.contains("usb") || label.contains("glasses")) {
                    target = route;
                    break;
                }
            }
            if (target != null) {
                MediaRouter.RouteInfo current = router.getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO);
                if (current != target) router.selectRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO, target);
            }
        } catch (Exception ignored) { }
        try {
            MediaRouter2 router = MediaRouter2.getInstance(c);
            MediaRouter2.RoutingController controller = router.getSystemController();
            if (controller != null) {
                for (MediaRoute2Info route : controller.getSelectableRoutes()) {
                    String label = String.valueOf(route.getName()).toLowerCase(Locale.ROOT);
                    if (bluetooth && (label.contains("airpod") || label.contains("bluetooth")
                            || label.contains("headphone") || label.contains("headset")
                            || label.contains("buds"))) {
                        controller.selectRoute(route);
                        return;
                    }
                    if (!bluetooth && (label.contains("usb") || label.contains("glasses"))) {
                        controller.selectRoute(route);
                        return;
                    }
                }
            }
        } catch (Exception ignored) { }
    }
}
