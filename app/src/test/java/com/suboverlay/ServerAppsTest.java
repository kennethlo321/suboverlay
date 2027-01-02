package com.suboverlay;

import static org.junit.Assert.*;

import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/**
 * Unit tests for user-selected third-party server apps across all 6 platforms
 * (Emby, Jellyfin, Kodi, Plex, Silo, Stremio):
 * config persistence, upgrade compatibility, sign-out/re-login behavior,
 * per-platform verification, multi-platform routing & error resilience,
 * device disambiguation, client exclusions, notice policy (4th miss),
 * picker helpers, and Other Players fallback.
 */
public class ServerAppsTest {

    private static SharedPreferences inMemoryPrefs(Map<String, Object> store) {
        SharedPreferences.Editor editor = (SharedPreferences.Editor) Proxy.newProxyInstance(
                SharedPreferences.Editor.class.getClassLoader(),
                new Class<?>[] { SharedPreferences.Editor.class },
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("putString".equals(name) && args != null && args.length == 2) {
                        if (args[1] == null) store.remove((String) args[0]);
                        else store.put((String) args[0], args[1]);
                        return proxy;
                    }
                    if ("putBoolean".equals(name) && args != null && args.length == 2) {
                        store.put((String) args[0], args[1]);
                        return proxy;
                    }
                    if ("putInt".equals(name) && args != null && args.length == 2) {
                        store.put((String) args[0], args[1]);
                        return proxy;
                    }
                    if ("putLong".equals(name) && args != null && args.length == 2) {
                        store.put((String) args[0], args[1]);
                        return proxy;
                    }
                    if ("remove".equals(name) && args != null && args.length == 1) {
                        store.remove((String) args[0]);
                        return proxy;
                    }
                    if ("clear".equals(name)) {
                        store.clear();
                        return proxy;
                    }
                    if ("commit".equals(name)) return true;
                    return proxy;
                });

        return (SharedPreferences) Proxy.newProxyInstance(
                SharedPreferences.class.getClassLoader(),
                new Class<?>[] { SharedPreferences.class },
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("edit".equals(name)) return editor;
                    if ("getString".equals(name) && args != null && args.length == 2) {
                        Object v = store.get((String) args[0]);
                        return v instanceof String ? v : args[1];
                    }
                    if ("getBoolean".equals(name) && args != null && args.length == 2) {
                        Object v = store.get((String) args[0]);
                        return v instanceof Boolean ? v : args[1];
                    }
                    if ("getInt".equals(name) && args != null && args.length == 2) {
                        Object v = store.get((String) args[0]);
                        return v instanceof Integer ? v : args[1];
                    }
                    if ("getLong".equals(name) && args != null && args.length == 2) {
                        Object v = store.get((String) args[0]);
                        return v instanceof Long ? v : args[1];
                    }
                    if ("contains".equals(name) && args != null && args.length == 1) {
                        return store.containsKey((String) args[0]);
                    }
                    return null;
                });
    }

    private static JSONObject sessionJson(
            String id, String itemId, String sourceId, int subIndex,
            String title, String mediaType, String client, String deviceName,
            long durationTicks, long positionTicks, boolean paused) throws Exception {
        JSONObject item = new JSONObject();
        item.put("Id", itemId);
        item.put("Name", title);
        item.put("MediaType", mediaType);
        item.put("RunTimeTicks", durationTicks);

        JSONObject playState = new JSONObject();
        if (sourceId != null) playState.put("MediaSourceId", sourceId);
        playState.put("SubtitleStreamIndex", subIndex);
        playState.put("PositionTicks", positionTicks);
        playState.put("IsPaused", paused);

        JSONObject s = new JSONObject();
        s.put("Id", id);
        s.put("UserId", "u1");
        s.put("Client", client);
        s.put("DeviceName", deviceName);
        s.put("NowPlayingItem", item);
        s.put("PlayState", playState);
        return s;
    }

    private static JSONObject sessionJson(
            String id, String itemId, String title, String mediaType,
            String client, String deviceName, long durationTicks, long positionTicks, boolean paused) throws Exception {
        return sessionJson(id, itemId, "src-" + itemId, -1, title, mediaType, client, deviceName,
                durationTicks, positionTicks, paused);
    }

    // 1. Add / remove list and adding the same app to both platforms
    @Test
    public void addRemoveAndDualPlatformLists() {
        SharedPreferences prefs = inMemoryPrefs(new HashMap<>());
        String pkg = "com.example.thirdpartyplayer";

        assertTrue(ServerAppsConfig.supportsCustomApps("emby"));
        assertTrue(ServerAppsConfig.supportsCustomApps("jellyfin"));
        assertTrue(ServerAppsConfig.supportsCustomApps("kodi"));
        assertTrue(ServerAppsConfig.supportsCustomApps("plex"));
        assertTrue(ServerAppsConfig.supportsCustomApps("silo"));
        assertTrue(ServerAppsConfig.supportsCustomApps("stremio"));
        assertFalse(ServerAppsConfig.supportsCustomApps("other"));

        ServerAppsConfig.addPackage(prefs, "emby", pkg);
        ServerAppsConfig.addPackage(prefs, "jellyfin", pkg);
        ServerAppsConfig.addPackage(prefs, "emby", pkg); // duplicate ignored

        assertTrue(ServerAppsConfig.contains(prefs, "emby", pkg));
        assertTrue(ServerAppsConfig.contains(prefs, "jellyfin", pkg));
        assertEquals(1, ServerAppsConfig.packages(prefs, "emby").size());
        assertEquals(1, ServerAppsConfig.packages(prefs, "jellyfin").size());
        assertArrayEquals(new String[] {"emby", "jellyfin"},
                MediaClient.platformsForPackage(prefs, pkg));

        ServerAppsConfig.removePackage(prefs, "emby", pkg);
        assertFalse(ServerAppsConfig.contains(prefs, "emby", pkg));
        assertTrue(ServerAppsConfig.contains(prefs, "jellyfin", pkg));
        assertArrayEquals(new String[] {"jellyfin"},
                MediaClient.platformsForPackage(prefs, pkg));
    }

    // 2. Sign-out preserves list, disables while signed out, and re-login restores
    @Test
    public void signOutPreservesListAndDisablesUntilReLogin() {
        SharedPreferences prefs = inMemoryPrefs(new HashMap<>());
        String pkg = "com.example.vidhub";
        ServerAppsConfig.addPackage(prefs, "emby", pkg);

        // Signed out initially: list exists, but inactive
        assertTrue(ServerAppsConfig.contains(prefs, "emby", pkg));
        assertFalse(MediaClient.hasSignedInServer(prefs, pkg));
        assertFalse(MediaClient.supportsServerSessions(prefs, pkg));
        assertFalse(MediaClient.isSupported(prefs, pkg));
        assertTrue(MediaClient.signedInServersForPackage(prefs, pkg).isEmpty());

        // Sign in to Emby -> becomes active
        PlatformConfig.saveEmbyConnection(prefs, "192.168.1.10:8096", "u1", "alice", "tok-emby");
        assertTrue(MediaClient.hasSignedInServer(prefs, pkg));
        assertTrue(MediaClient.supportsServerSessions(prefs, pkg));
        assertTrue(MediaClient.isSupported(prefs, pkg));
        List<MediaClient> active = MediaClient.signedInServersForPackage(prefs, pkg);
        assertEquals(1, active.size());
        assertEquals("emby", active.get(0).platformId());

        // Sign out of Emby -> list preserved, inactive
        PlatformConfig.signOut(prefs, "emby");
        assertTrue(ServerAppsConfig.contains(prefs, "emby", pkg));
        assertFalse(MediaClient.hasSignedInServer(prefs, pkg));
        assertFalse(MediaClient.supportsServerSessions(prefs, pkg));
        assertFalse(MediaClient.isSupported(prefs, pkg));
        assertTrue(MediaClient.signedInServersForPackage(prefs, pkg).isEmpty());

        // Re-login -> automatically restored
        PlatformConfig.saveEmbyConnection(prefs, "192.168.1.10:8096", "u1", "alice", "tok-emby-2");
        assertTrue(MediaClient.hasSignedInServer(prefs, pkg));
        assertTrue(MediaClient.isSupported(prefs, pkg));
        assertEquals(1, MediaClient.signedInServersForPackage(prefs, pkg).size());
    }

    // 3. Built-in apps remain completely unchanged
    @Test
    public void builtInAppsUnchanged() {
        SharedPreferences prefs = inMemoryPrefs(new HashMap<>());
        String officialEmby = "tv.emby.embyatv";

        assertArrayEquals(new String[] {"emby"}, MediaClient.platformsForPackage(prefs, officialEmby));
        assertFalse(MediaClient.isUserCustomServerApp(prefs, officialEmby));

        // Even if user also adds official Emby to Jellyfin, built-in Emby remains first and it's not a user-only custom app
        ServerAppsConfig.addPackage(prefs, "jellyfin", officialEmby);
        assertArrayEquals(new String[] {"emby", "jellyfin"}, MediaClient.platformsForPackage(prefs, officialEmby));
        assertFalse(MediaClient.isUserCustomServerApp(prefs, officialEmby));
    }

    // 4. Two devices playing the same video -> picks only unique matching DeviceName
    @Test
    public void strictTitleMatchDisambiguatesTwoDevicesByDeviceName() throws Exception {
        long durTicks = 3600L * 10_000_000L;
        JSONArray sessions = new JSONArray();
        sessions.put(sessionJson("s1", "item-living", "Dune", "Video", "VidHub", "Living Room TV", durTicks, 1000L, false));
        sessions.put(sessionJson("s2", "item-bedroom", "Dune", "Video", "VidHub", "Pixel 9", durTicks, 2000L, false));

        Emby.Playing picked = MediaClient.parseStrictTitlePlaying(
                sessions, "u1", "Dune", 3600_000L, "Pixel 9", "My Phone");
        assertNotNull(picked);
        assertEquals("item-bedroom", picked.itemId);

        // Matches globalDeviceName when Build.MODEL differs
        Emby.Playing pickedByGlobal = MediaClient.parseStrictTitlePlaying(
                sessions, "u1", "Dune", 3600_000L, "AFTMM", "Living Room TV");
        assertNotNull(pickedByGlobal);
        assertEquals("item-living", pickedByGlobal.itemId);
    }

    // 5. Two same-model devices playing different items with the same title -> rejected (never guesses)
    @Test
    public void twoSameModelDevicesDifferentItemsRejectedAsNotFound() throws Exception {
        long durTicks = 3600L * 10_000_000L;
        JSONArray sessions = new JSONArray();
        sessions.put(sessionJson("s1", "item-1", "Dune", "Video", "VidHub", "Pixel 9", durTicks, 1000L, false));
        sessions.put(sessionJson("s2", "item-2", "Dune", "Video", "VidHub", "Pixel 9", durTicks, 2000L, false));

        assertNull(MediaClient.parseStrictTitlePlaying(
                sessions, "u1", "Dune", 3600_000L, "Pixel 9", "Pixel 9"));

        // Title-less device session also returns ambiguous (not found)
        MediaClient.SessionState st = MediaClient.parseDeviceSession(
                sessions, "u1", "com.example.vidhub", "Pixel 9", "Pixel 9", 0L);
        assertNotNull(st);
        assertTrue(st.ambiguous);
        assertFalse(st.active);
        assertNull(st.playing);
    }

    // 5b. Multiple matched sessions with the exact same itemId AND MediaSourceId -> accepted
    @Test
    public void multipleSessionsWithSameItemIdAndMediaSourceIdAreAccepted() throws Exception {
        long durTicks = 3600L * 10_000_000L;

        // Same itemId + same MediaSourceId on two same-model devices -> identical content, accepted
        JSONArray sameBoth = new JSONArray();
        sameBoth.put(sessionJson("s1", "item-same", "src-same", 2, "Dune", "Video", "VidHub", "Pixel 9", durTicks, 1000L, false));
        sameBoth.put(sessionJson("s2", "item-same", "src-same", 4, "Dune", "Video", "VidHub", "Pixel 9", durTicks, 2000L, false));
        Emby.Playing pickedSame = MediaClient.parseStrictTitlePlaying(
                sameBoth, "u1", "Dune", 3600_000L, "Pixel 9", "Pixel 9");
        assertNotNull(pickedSame);
        assertEquals("item-same", pickedSame.itemId);
        assertEquals("src-same", pickedSame.sourceId);

        // Same itemId + same MediaSourceId on two different devices -> still prefers this device's subtitle index
        JSONArray sameTwoDevs = new JSONArray();
        sameTwoDevs.put(sessionJson("s1", "item-same", "src-same", 1, "Dune", "Video", "VidHub", "Other TV", durTicks, 1000L, false));
        sameTwoDevs.put(sessionJson("s2", "item-same", "src-same", 5, "Dune", "Video", "VidHub", "My TV", durTicks, 2000L, false));
        Emby.Playing pickedMine = MediaClient.parseStrictTitlePlaying(
                sameTwoDevs, "u1", "Dune", 3600_000L, "My TV", "My TV");
        assertNotNull(pickedMine);
        assertEquals("item-same", pickedMine.itemId);
        assertEquals(5, pickedMine.subtitle);

        // Same itemId but DIFFERENT MediaSourceId (e.g. different rip/version) -> rejected when ambiguous
        JSONArray diffSource = new JSONArray();
        diffSource.put(sessionJson("s1", "item-same", "src-4k", 1, "Dune", "Video", "VidHub", "Pixel 9", durTicks, 1000L, false));
        diffSource.put(sessionJson("s2", "item-same", "src-1080p", 2, "Dune", "Video", "VidHub", "Pixel 9", durTicks, 2000L, false));
        assertNull(MediaClient.parseStrictTitlePlaying(
                diffSource, "u1", "Dune", 3600_000L, "Pixel 9", "Pixel 9"));
    }

    // 5c. CaptionService.queryPlaying routes user-added apps to playingStrict (never playing)
    @Test
    public void queryPlayingRoutesUserAddedAppToPlayingStrict() throws Exception {
        SharedPreferences prefs = inMemoryPrefs(new HashMap<>());
        String customPkg = "com.example.vidhub";
        ServerAppsConfig.addPackage(prefs, "emby", customPkg);
        PlatformConfig.saveEmbyConnection(prefs, "192.168.1.10:8096", "u1", "alice", "tok-emby");

        final int[] calls = {0, 0}; // [0]=playing, [1]=playingStrict
        MediaClient spy = new MediaClient() {
            @Override public String platformId() { return "emby"; }
            @Override public Emby.Playing playing(String s, long d, boolean l) {
                calls[0]++;
                Emby.Playing p = new Emby.Playing();
                p.itemId = "item-other-tv";
                return p;
            }
            @Override public Emby.Playing playingStrict(String s, long d, String m, String g) {
                calls[1]++;
                Emby.Playing p = new Emby.Playing();
                p.itemId = "item-this-device";
                return p;
            }
            @Override public Emby.Playing recent(String s, long d) { return null; }
            @Override public Info info(Emby.Playing p) { return new Info(); }
            @Override public String download(String itemId, Emby.Subtitle t) { return ""; }
        };

        // User-added app MUST call playingStrict (used by find, choiceInPlayer, and allowStaleRefresh)
        Emby.Playing customRes = CaptionService.queryPlaying(
                prefs, customPkg, spy, "Dune", 3600_000L, true, "My TV", "My TV");
        assertNotNull(customRes);
        assertEquals("item-this-device", customRes.itemId);
        assertEquals(0, calls[0]);
        assertEquals(1, calls[1]);

        // Built-in official app keeps normal playing()
        Emby.Playing builtInRes = CaptionService.queryPlaying(
                prefs, "tv.emby.embyatv", spy, "Dune", 3600_000L, false, "My TV", "My TV");
        assertNotNull(builtInRes);
        assertEquals("item-other-tv", builtInRes.itemId);
        assertEquals(1, calls[0]);
        assertEquals(1, calls[1]);
    }

    // 6. Duration-only match is rejected for user-added apps
    @Test
    public void durationOnlyMatchRejectedForUserAddedApp() throws Exception {
        long durTicks = 3600L * 10_000_000L;
        JSONArray sessions = new JSONArray();
        sessions.put(sessionJson("s1", "item-other", "Totally Different Movie", "Video",
                "VidHub", "Pixel 9", durTicks, 1000L, false));

        // Exact same duration (3600s), same device, different title -> must be null
        assertNull(MediaClient.parseStrictTitlePlaying(
                sessions, "u1", "Dune", 3600_000L, "Pixel 9", "Pixel 9"));
    }

    // 7. Title-less unique device match succeeds for user-added app
    @Test
    public void titleLessUniqueDeviceMatchSucceeds() throws Exception {
        long durTicks = 2700L * 10_000_000L;
        long posTicks = 123_000L * 10_000L;
        JSONArray sessions = new JSONArray();
        sessions.put(sessionJson("s-other", "item-other", "Other Show", "Video",
                "VidHub", "iPad Pro", durTicks, 50_000L, false));
        sessions.put(sessionJson("s-mine", "item-mine", "My Show", "Video",
                "VidHub", "TCL Fire TV", durTicks, posTicks, false));

        MediaClient.SessionState st = MediaClient.parseDeviceSession(
                sessions, "u1", "com.example.vidhub", "AFTKRT", "TCL Fire TV", 0L);
        assertNotNull(st);
        assertFalse(st.ambiguous);
        assertTrue(st.active);
        assertNotNull(st.playing);
        assertEquals("item-mine", st.playing.itemId);
        assertEquals(123_000L, st.positionMs);
    }

    // 8. Title-less matching excludes SubOverlay and known built-in clients
    @Test
    public void titleLessMatchExcludesSubOverlayAndKnownBuiltInClients() throws Exception {
        long durTicks = 2700L * 10_000_000L;
        JSONArray sessions = new JSONArray();
        sessions.put(sessionJson("s-sub", "item-sub", "Movie A", "Video",
                "SubOverlay", "Pixel 9", durTicks, 1000L, false));
        sessions.put(sessionJson("s-emby", "item-emby", "Movie B", "Video",
                "Emby for Android", "Pixel 9", durTicks, 2000L, false));
        sessions.put(sessionJson("s-jf", "item-jf", "Movie C", "Video",
                "Jellyfin AndroidTV", "Pixel 9", durTicks, 3000L, false));

        // None of those belong to the third-party app -> inactive / not found
        MediaClient.SessionState none = MediaClient.parseDeviceSession(
                sessions, "u1", "com.example.vidhub", "Pixel 9", "Pixel 9", 0L);
        assertNotNull(none);
        assertFalse(none.active);
        assertFalse(none.ambiguous);
        assertNull(none.playing);

        // Add the actual third-party client on the same device -> uniquely matched
        sessions.put(sessionJson("s-tp", "item-tp", "Movie D", "Video",
                "VidHub", "Pixel 9", durTicks, 4000L, false));
        MediaClient.SessionState st = MediaClient.parseDeviceSession(
                sessions, "u1", "com.example.vidhub", "Pixel 9", "Pixel 9", 0L);
        assertNotNull(st);
        assertTrue(st.active);
        assertEquals("item-tp", st.playing.itemId);
    }

    // 9. Not-reporting-playback notice shown on the 4th miss (~12-15s), at most once per video, never on network/auth error
    @Test
    public void noServerPlaybackNoticeShownOnFourthMissAtMostOncePerVideo() {
        // Below threshold (1, 2, 3 misses) -> false
        assertFalse(NoticePolicy.shouldShowNoServerPlaybackNotice(true, true, false, true, 1, false));
        assertFalse(NoticePolicy.shouldShowNoServerPlaybackNotice(true, true, false, true, 2, false));
        assertFalse(NoticePolicy.shouldShowNoServerPlaybackNotice(true, true, false, true, 3, false));

        // At threshold (4th miss) with server OK, no error, playing, not yet shown -> true
        assertTrue(NoticePolicy.shouldShowNoServerPlaybackNotice(true, true, false, true, 4, false));

        // Already shown for this video -> false (at most once per video, even while retries continue)
        assertFalse(NoticePolicy.shouldShowNoServerPlaybackNotice(true, true, false, true, 4, true));
        assertFalse(NoticePolicy.shouldShowNoServerPlaybackNotice(true, true, false, true, 5, true));
        assertFalse(NoticePolicy.shouldShowNoServerPlaybackNotice(true, true, false, true, 6, true));

        // Network or auth error -> false (existing error notices handle it)
        assertFalse(NoticePolicy.shouldShowNoServerPlaybackNotice(true, true, true, true, 4, false));
        assertFalse(NoticePolicy.shouldShowNoServerPlaybackNotice(true, false, false, true, 4, false));

        // Not actively playing -> false
        assertFalse(NoticePolicy.shouldShowNoServerPlaybackNotice(true, true, false, false, 4, false));

        // Built-in app (not user-added) -> false
        assertFalse(NoticePolicy.shouldShowNoServerPlaybackNotice(false, true, false, true, 4, false));
    }

    // 10. Other Players fallback when app is enabled in both server platform and Other Players
    @Test
    public void otherPlayersFallbackWhenEnabledInBoth() {
        SharedPreferences prefs = inMemoryPrefs(new HashMap<>());
        String pkg = "com.example.dualplayer";

        ServerAppsConfig.addPackage(prefs, "jellyfin", pkg);
        OtherPlayersConfig.addCustomPackage(prefs, pkg);

        // Signed in to Jellyfin: hybrid mode tries Jellyfin first, then falls back to Other Players
        PlatformConfig.saveConnection(prefs, "jellyfin", "192.168.1.20:8096", "bob", "tok-jf");
        assertTrue(MediaClient.hasSignedInServer(prefs, pkg));
        assertTrue(MediaClient.isHybridAddonPlayer(prefs, pkg));
        assertTrue(MediaClient.isUserCustomServerApp(prefs, pkg));
        assertEquals(1, MediaClient.signedInServersForPackage(prefs, pkg).size());
        assertEquals("jellyfin", MediaClient.signedInServersForPackage(prefs, pkg).get(0).platformId());

        // Signed out of Jellyfin: server list preserved but inactive; Other Players still supports it
        PlatformConfig.signOut(prefs, "jellyfin");
        assertTrue(ServerAppsConfig.contains(prefs, "jellyfin", pkg));
        assertFalse(MediaClient.hasSignedInServer(prefs, pkg));
        assertFalse(MediaClient.isHybridAddonPlayer(prefs, pkg));
        assertTrue(MediaClient.isSupported(prefs, pkg));
    }

    // 11. System app filter helper
    @Test
    public void systemAppFilterHelperExcludesOnlyPreinstalledUnupdatedApps() {
        assertTrue(PlatformsPage.isPreinstalledSystemApp(ApplicationInfo.FLAG_SYSTEM));
        assertFalse(PlatformsPage.isPreinstalledSystemApp(
                ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP));
        assertFalse(PlatformsPage.isPreinstalledSystemApp(0));
    }

    // 12. Equal-height split measurement rule & right-pane focus scroll visibility
    @Test
    public void equalHeightSplitMatchesLeftHeightAndPreventsClippedHeader() {
        // Even width: 1000px total, 16px gap, left column 660px -> leftW=492, rightW=492, equalH=660
        int[] even = PlatformsPage.computeSplitColumns(1000, 16, 660);
        assertEquals(492, even[0]);
        assertEquals(492, even[1]);
        assertEquals(660, even[2]);

        // Odd width: 1001px total, 16px gap -> widths sum exactly to total - gap, height matches left
        int[] odd = PlatformsPage.computeSplitColumns(1001, 16, 540);
        assertEquals(1001 - 16, odd[0] + odd[1]);
        assertEquals(540, odd[2]);

        // Right pane scroll visibility: when content fits, scrollY is always 0
        assertEquals(0, PlatformsPage.computePaneScrollTargetY(120, 660, 500, 200, 260, 24));

        // When focused child fits within viewport from y=0, snaps back to 0 so top title is never half-clipped
        assertEquals(0, PlatformsPage.computePaneScrollTargetY(80, 660, 1000, 120, 200, 24));

        // When focused child is below current viewport, scrolls so full item + bottom margin are visible
        assertEquals(164, PlatformsPage.computePaneScrollTargetY(0, 660, 1000, 740, 800, 24));

        // Clamped to maxScroll (contentH - viewportH)
        assertEquals(340, PlatformsPage.computePaneScrollTargetY(0, 660, 1000, 950, 1000, 24));
    }

    // 13. Toggling switches in server apps picker persists add/remove accurately
    @Test
    public void toggleServerCustomAppPersistsSelection() {
        SharedPreferences prefs = inMemoryPrefs(new HashMap<>());
        String pkg = "com.example.vidhub";

        assertTrue(PlatformsPage.toggleServerCustomApp(prefs, "emby", pkg));
        assertTrue(ServerAppsConfig.contains(prefs, "emby", pkg));
        assertFalse(ServerAppsConfig.contains(prefs, "jellyfin", pkg));

        assertTrue(PlatformsPage.toggleServerCustomApp(prefs, "jellyfin", pkg));
        assertTrue(ServerAppsConfig.contains(prefs, "jellyfin", pkg));

        // Toggle Emby OFF -> removed from Emby only, Jellyfin unaffected
        assertFalse(PlatformsPage.toggleServerCustomApp(prefs, "emby", pkg));
        assertFalse(ServerAppsConfig.contains(prefs, "emby", pkg));
        assertTrue(ServerAppsConfig.contains(prefs, "jellyfin", pkg));
    }

    // 14. Selected-but-uninstalled app appears at the top and can be toggled off
    @Test
    public void uninstalledSelectedAppListedFirstAndCanBeToggledOff() {
        SharedPreferences prefs = inMemoryPrefs(new HashMap<>());
        String uninstalledPkg = "com.removed.player";
        ServerAppsConfig.addPackage(prefs, "emby", uninstalledPkg);

        Map<String, String> installed = new HashMap<>();
        installed.put("com.example.alpha", "Alpha Player");
        installed.put("com.example.beta", "Beta Player");

        List<PlatformsPage.ServerAppPickerItem> items = PlatformsPage.buildServerAppPickerItems(
                ServerAppsConfig.packages(prefs, "emby"), installed);
        assertEquals(3, items.size());

        PlatformsPage.ServerAppPickerItem first = items.get(0);
        assertEquals(uninstalledPkg, first.pkg);
        assertEquals(uninstalledPkg, first.label);
        assertFalse(first.installed);
        assertTrue(first.initiallySelected);

        // User clicks the uninstalled row to turn it off
        assertFalse(PlatformsPage.toggleServerCustomApp(prefs, "emby", uninstalledPkg));
        assertFalse(ServerAppsConfig.contains(prefs, "emby", uninstalledPkg));
        assertTrue(ServerAppsConfig.packages(prefs, "emby").isEmpty());
    }

    // 15. Ordering rule: selected apps first (including uninstalled), then unselected installed apps A-Z
    @Test
    public void pickerOrderPlacesSelectedFirstThenUnselectedByName() {
        List<String> selected = java.util.Arrays.asList(
                "com.example.zebra",
                "com.removed.mid",
                "com.example.alpha");
        Map<String, String> installed = new HashMap<>();
        installed.put("com.example.zebra", "Zebra Player");
        installed.put("com.example.alpha", "Alpha Player");
        installed.put("com.example.moon", "Moon Video");
        installed.put("com.example.beta", "Beta Cinema");
        installed.put("com.example.delta", "delta player");

        List<PlatformsPage.ServerAppPickerItem> items =
                PlatformsPage.buildServerAppPickerItems(selected, installed);
        assertEquals(6, items.size());

        // Group 1: selected (sorted A-Z by label, case-insensitive)
        assertEquals("com.example.alpha", items.get(0).pkg);
        assertTrue(items.get(0).initiallySelected);
        assertTrue(items.get(0).installed);

        assertEquals("com.removed.mid", items.get(1).pkg);
        assertTrue(items.get(1).initiallySelected);
        assertFalse(items.get(1).installed);

        assertEquals("com.example.zebra", items.get(2).pkg);
        assertTrue(items.get(2).initiallySelected);
        assertTrue(items.get(2).installed);

        // Group 2: unselected installed (sorted A-Z by label, case-insensitive)
        assertEquals("com.example.beta", items.get(3).pkg);
        assertFalse(items.get(3).initiallySelected);

        assertEquals("com.example.delta", items.get(4).pkg);
        assertFalse(items.get(4).initiallySelected);

        assertEquals("com.example.moon", items.get(5).pkg);
        assertFalse(items.get(5).initiallySelected);
    }

    // 16. Add/remove across all 6 platforms and multi-platform enabling for the same app
    @Test
    public void allSixPlatformsAddRemoveAndMultiPlatformSelection() {
        SharedPreferences prefs = inMemoryPrefs(new HashMap<>());
        String pkg = "com.example.universalplayer";
        String[] allSix = {"emby", "jellyfin", "kodi", "plex", "silo", "stremio"};

        for (String p : allSix) {
            assertTrue(p + " should support custom apps", ServerAppsConfig.supportsCustomApps(p));
            ServerAppsConfig.addPackage(prefs, p, pkg);
            assertTrue(ServerAppsConfig.contains(prefs, p, pkg));
        }
        assertArrayEquals(allSix, MediaClient.platformsForPackage(prefs, pkg));

        // Removing from Kodi and Stremio leaves the other 4 intact
        ServerAppsConfig.removePackage(prefs, "kodi", pkg);
        ServerAppsConfig.removePackage(prefs, "stremio", pkg);
        assertFalse(ServerAppsConfig.contains(prefs, "kodi", pkg));
        assertFalse(ServerAppsConfig.contains(prefs, "stremio", pkg));
        assertArrayEquals(new String[] {"emby", "jellyfin", "plex", "silo"},
                MediaClient.platformsForPackage(prefs, pkg));
    }

    // 17. Upgrade preserves existing Emby & Jellyfin selections stored under server_apps_emby / server_apps_jellyfin
    @Test
    public void upgradePreservesExistingEmbyAndJellyfinSelections() {
        Map<String, Object> legacyStore = new HashMap<>();
        legacyStore.put("server_apps_emby", "com.example.vidhub\ncom.example.hills");
        legacyStore.put("server_apps_jellyfin", "com.example.vidhub");
        SharedPreferences prefs = inMemoryPrefs(legacyStore);

        assertTrue(ServerAppsConfig.contains(prefs, "emby", "com.example.vidhub"));
        assertTrue(ServerAppsConfig.contains(prefs, "emby", "com.example.hills"));
        assertTrue(ServerAppsConfig.contains(prefs, "jellyfin", "com.example.vidhub"));
        assertArrayEquals(new String[] {"emby", "jellyfin"},
                MediaClient.platformsForPackage(prefs, "com.example.vidhub"));
        assertTrue(ServerAppsConfig.packages(prefs, "plex").isEmpty());
        assertTrue(ServerAppsConfig.packages(prefs, "kodi").isEmpty());
    }

    // 18. Kodi verification: rejects another Kodi on another device, accepts matching title or consistent playback
    @Test
    public void kodiMatchesMediaSessionRejectsOtherDeviceAndVerifiesMatch() throws Exception {
        JSONObject item = new JSONObject()
                .put("title", "Dune")
                .put("type", "movie");
        MediaClient.SessionState kodiProps = new MediaClient.SessionState(true, false, 300_000L, 0L, 0L);

        // Another Kodi on another device playing a different movie at a different position -> rejected
        assertFalse(Kodi.matchesMediaSession("Oppenheimer", item, kodiProps, 45_000L, false, true));

        // Another Kodi playing while this device is paused -> rejected even at similar position
        assertFalse(Kodi.matchesMediaSession("", item, kodiProps, 300_500L, true, true));

        // Matching title -> accepted
        assertTrue(Kodi.matchesMediaSession("Dune", item, kodiProps, 10_000L, false, true));

        // Blank MediaSession title but consistent position (within 8s) and same play/pause state -> accepted
        assertTrue(Kodi.matchesMediaSession("", item, kodiProps, 303_000L, false, true));

        // Episode S/E mismatch -> rejected
        JSONObject epItem = new JSONObject()
                .put("showtitle", "Severance")
                .put("title", "Hello, Ms. Cobel")
                .put("season", 2)
                .put("episode", 1);
        assertTrue(Kodi.matchesMediaSession("Severance S02E01", epItem, kodiProps, 10_000L, false, true));
        assertFalse(Kodi.matchesMediaSession("Severance S02E02", epItem, kodiProps, 10_000L, false, true));
    }

    // 19. Plex shared account: /status/sessions HTTP 403 is NOT auth expired and falls back to /library/onDeck & /search
    @Test
    public void plexSessions403NotAuthExpiredAndFallsBackToOnDeckAndSearch() throws Exception {
        java.net.ServerSocket server = new java.net.ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"));
        Thread serverThread = new Thread(() -> {
            while (!server.isClosed()) {
                try (java.net.Socket sock = server.accept();
                     java.io.BufferedReader in = new java.io.BufferedReader(
                             new java.io.InputStreamReader(sock.getInputStream(), java.nio.charset.StandardCharsets.UTF_8));
                     java.io.OutputStream out = sock.getOutputStream()) {
                    String reqLine = in.readLine();
                    if (reqLine == null) continue;
                    String line;
                    while ((line = in.readLine()) != null && !line.isEmpty()) {
                        // consume request headers
                    }
                    String[] parts = reqLine.split(" ");
                    String path = parts.length > 1 ? parts[1] : "/";
                    int status;
                    String reason;
                    String bodyStr;
                    if (path.startsWith("/status/sessions")) {
                        status = 403;
                        reason = "Forbidden";
                        bodyStr = "Forbidden";
                    } else if (path.startsWith("/library/onDeck")) {
                        status = 200;
                        reason = "OK";
                        bodyStr = "{\"MediaContainer\":{\"Metadata\":[{\"ratingKey\":\"rk-ondeck\",\"type\":\"episode\",\"grandparentTitle\":\"Severance\",\"title\":\"Hello Ms Cobel\",\"parentIndex\":2,\"index\":1,\"duration\":3000000}]}}";
                    } else if (path.startsWith("/search")) {
                        status = 200;
                        reason = "OK";
                        bodyStr = "{\"MediaContainer\":{\"Metadata\":[{\"ratingKey\":\"rk-search\",\"type\":\"movie\",\"title\":\"Inception\",\"year\":2010,\"duration\":8880000}]}}";
                    } else {
                        status = 404;
                        reason = "Not Found";
                        bodyStr = "Not Found";
                    }
                    byte[] body = bodyStr.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    String headers = "HTTP/1.1 " + status + " " + reason + "\r\n"
                            + "Content-Type: application/json; charset=utf-8\r\n"
                            + "Content-Length: " + body.length + "\r\n"
                            + "Connection: close\r\n\r\n";
                    out.write(headers.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                    out.write(body);
                    out.flush();
                } catch (java.io.IOException ignored) {
                    if (server.isClosed()) break;
                }
            }
        });
        serverThread.setDaemon(true);
        serverThread.start();
        try {
            Plex plex = new Plex("test-client");
            plex.base = "http://127.0.0.1:" + server.getLocalPort();
            plex.token = "shared-token";

            // OnDeck match succeeds without throwing auth-expired Failure
            Emby.Playing ep = plex.playingStrict("Severance S02E01", 3000_000L, "Pixel 9", "Pixel 9");
            assertNotNull(ep);
            assertEquals("rk-ondeck", ep.itemId);

            // Search match succeeds when OnDeck does not contain the movie
            Emby.Playing movie = plex.playingStrict("Inception", 40_000L, "Pixel 9", "Pixel 9");
            assertNotNull(movie);
            assertEquals("rk-search", movie.itemId);

            // sessionState on 403 returns inactive instead of throwing auth expired
            MediaClient.SessionState st = plex.sessionState("rk-search");
            assertNotNull(st);
            assertFalse(st.active);
        } finally {
            server.close();
            serverThread.join(1000L);
        }
    }

    // 20. Plex same-title videos: prefers this device in sessions; rejects ambiguous ties in sessions and catalog
    @Test
    public void plexSameTitlePrefersThisDeviceAndRejectsAmbiguousTies() throws Exception {
        JSONArray sessions = new JSONArray();
        sessions.put(new JSONObject()
                .put("ratingKey", "rk-living")
                .put("type", "movie")
                .put("title", "Dune")
                .put("duration", 9300_000L)
                .put("Player", new JSONObject().put("title", "Living Room TV").put("device", "Shield")));
        sessions.put(new JSONObject()
                .put("ratingKey", "rk-phone")
                .put("type", "movie")
                .put("title", "Dune")
                .put("duration", 9300_000L)
                .put("Player", new JSONObject().put("title", "Pixel 9").put("device", "Pixel 9")));

        Emby.Playing mine = Plex.matchSessions(sessions, "Dune", 9300_000L, false, true, "Pixel 9", "My Phone");
        assertNotNull(mine);
        assertEquals("rk-phone", mine.itemId);

        // Neither matches this device -> ambiguous tie between distinct ratingKeys -> null
        assertNull(Plex.matchSessions(sessions, "Dune", 9300_000L, false, true, "Fire TV", "Bedroom TV"));

        // Catalog fallback with two same-title movies and untrusted duration + no year -> null (never guesses)
        JSONArray catalog = new JSONArray();
        catalog.put(new JSONObject().put("ratingKey", "rk-1984").put("type", "movie").put("title", "Dune").put("year", 1984).put("duration", 8220_000L));
        catalog.put(new JSONObject().put("ratingKey", "rk-2021").put("type", "movie").put("title", "Dune").put("year", 2021).put("duration", 9300_000L));
        assertNull(Plex.matchStrictCatalog(catalog, "Dune", 40_000L));

        // With year in title -> uniquely picks Dune (2021)
        Emby.Playing byYear = Plex.matchStrictCatalog(catalog, "Dune (2021)", 40_000L);
        assertNotNull(byYear);
        assertEquals("rk-2021", byYear.itemId);
    }

    // 21. Silo title match vs mismatch (never duration-only)
    @Test
    public void siloTitleMatchAndMismatchNeverGuessesByDurationAlone() throws Exception {
        JSONArray items = new JSONArray();
        items.put(new JSONObject().put("Id", "silo-1").put("Name", "Interstellar").put("Type", "Movie").put("RunTimeTicks", 10140_000L * 10_000L));
        items.put(new JSONObject().put("Id", "silo-2").put("Name", "Tenet").put("Type", "Movie").put("RunTimeTicks", 9000_000L * 10_000L));

        // Exact title match succeeds even when MediaSession duration is wrong/short (40s)
        Emby.Playing hit = Silo.matchByNameAndDuration(items, "Interstellar", 40_000L, true);
        assertNotNull(hit);
        assertEquals("silo-1", hit.itemId);

        // Same exact duration as Tenet (9000s) but different title -> rejected (never duration-only)
        assertNull(Silo.matchByNameAndDuration(items, "Oppenheimer", 9000_000L, true));

        // Duplicate same-title items with untrusted duration -> rejected when requireUnique is true
        JSONArray dup = new JSONArray();
        dup.put(new JSONObject().put("Id", "silo-a").put("Name", "Dune").put("Type", "Movie").put("RunTimeTicks", 8220_000L * 10_000L));
        dup.put(new JSONObject().put("Id", "silo-b").put("Name", "Dune").put("Type", "Movie").put("RunTimeTicks", 9300_000L * 10_000L));
        assertNull(Silo.matchByNameAndDuration(dup, "Dune", 40_000L, true));
    }

    // 22. Stremio: library record match vs no library record (different account -> Cinemeta title confirmation)
    @Test
    public void stremioWithAndWithoutLibraryRecord() throws Exception {
        Stremio.clearCache();
        List<Stremio.LibraryEntry> lib = java.util.Arrays.asList(
                new Stremio.LibraryEntry("tt11280740", "Severance", "tt11280740:2:1"),
                new Stremio.LibraryEntry("tt1375666", "Inception", "tt1375666")
        );

        // With library record: matches movie and series (enforcing S/E)
        Stremio withLib = new Stremio(authKey -> lib, (prefs, out) -> {});
        withLib.authKey = "tok-stremio";
        Emby.Playing hitEp = withLib.playingStrict("Severance S02E01", 3000_000L, "TV", "TV");
        assertNotNull(hitEp);
        assertEquals("tt11280740:2:1", hitEp.itemId);
        Info epInfo = withLib.info(hitEp);
        assertEquals("tt11280740", epInfo.imdb);
        assertEquals(2, epInfo.season);
        assertEquals(1, epInfo.episode);

        // Without library record (fork using different account): Cinemeta confirms IMDb ID -> accepted
        Stremio.clearCache();
        Stremio cinemetaOk = new Stremio(authKey -> java.util.Collections.emptyList(), (prefs, out) -> {
            if ("Dune".equalsIgnoreCase(out.title)) out.imdb = "tt1160419";
        });
        cinemetaOk.authKey = "tok-stremio";
        Emby.Playing fallbackHit = cinemetaOk.playingStrict("Dune", 9300_000L, "TV", "TV");
        assertNotNull(fallbackHit);
        assertEquals("tt1160419", cinemetaOk.info(fallbackHit).imdb);

        // Without library record and Cinemeta cannot confirm IMDb ID -> returns null (never searches unconfirmed title)
        Stremio.clearCache();
        Stremio cinemetaMiss = new Stremio(authKey -> java.util.Collections.emptyList(), (prefs, out) -> {});
        cinemetaMiss.authKey = "tok-stremio";
        assertNull(cinemetaMiss.playingStrict("Totally Unknown Clip", 9300_000L, "TV", "TV"));
    }

    // 23. Multi-platform: connection failure on one platform never stops remaining platforms
    @Test
    public void multiPlatformConnectionFailureContinuesToNextPlatform() {
        SharedPreferences prefs = inMemoryPrefs(new HashMap<>());
        String pkg = "com.example.multiplayer";
        ServerAppsConfig.addPackage(prefs, "emby", pkg);
        ServerAppsConfig.addPackage(prefs, "plex", pkg);

        MediaClient failingEmby = new MediaClient() {
            @Override public String platformId() { return "emby"; }
            @Override public Emby.Playing playing(String s, long d, boolean l) throws java.io.IOException {
                throw new java.io.IOException("Connection refused");
            }
            @Override public Emby.Playing playingStrict(String s, long d, String m, String g) throws java.io.IOException {
                throw new java.io.IOException("Connection refused");
            }
            @Override public Emby.Playing recent(String s, long d) { return null; }
            @Override public Info info(Emby.Playing p) { return new Info(); }
            @Override public String download(String itemId, Emby.Subtitle t) { return ""; }
        };

        MediaClient workingPlex = new MediaClient() {
            @Override public String platformId() { return "plex"; }
            @Override public Emby.Playing playing(String s, long d, boolean l) { return null; }
            @Override public Emby.Playing playingStrict(String s, long d, String m, String g) {
                Emby.Playing p = new Emby.Playing();
                p.itemId = "rk-matched";
                return p;
            }
            @Override public Emby.Playing recent(String s, long d) { return null; }
            @Override public Info info(Emby.Playing p) { return new Info(); }
            @Override public String download(String itemId, Emby.Subtitle t) { return ""; }
        };

        CaptionService.MultiPlatformResult res = CaptionService.queryMultiPlatform(
                prefs, pkg, java.util.Arrays.asList(failingEmby, workingPlex),
                "Dune", "", 9300_000L, "Pixel 9", "Pixel 9",
                new java.util.concurrent.atomic.AtomicBoolean(false), null, 0L, false, false);

        assertNotNull(res);
        assertTrue(res.anyRespondedOk);
        assertNotNull(res.firstError);
        assertSame(workingPlex, res.matchedClient);
        assertNotNull(res.playing);
        assertEquals("rk-matched", res.playing.itemId);
    }
}
