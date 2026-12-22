package org.example.cap;

import android.app.usage.UsageEvents;
import org.example.focus.UsageSource;
import org.example.focus.Coordinator;
import zen.ProjectionTimeline;
import zen.ProjectionSpan;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

final class ScreenUsage {
    private static final List<String> SYSTEM_SURFACES = Arrays.asList(
            "com.android.systemui", "com.sec.android.app.launcher",
            "com.google.android.apps.nexuslauncher", "com.android.launcher3");

    static JSONObject read(Context context) throws JSONException {
        UsageStatsManager manager = context.getSystemService(UsageStatsManager.class);
        if (manager == null) return null;
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        LocalDate firstDay = today.minusDays(15);
        long[] boundaries = new long[17];
        for (int i = 0; i < boundaries.length; i++) {
            boundaries[i] = firstDay.plusDays(i).atStartOfDay(zone).toInstant().toEpochMilli();
        }
        UsageEvents events = UsageSource.query(manager,boundaries[0],now,false);
        if (events == null) return null;

        PackageManager packages = context.getPackageManager();
        Set<String> ignored = new HashSet<>(SYSTEM_SURFACES);
        ResolveInfo home = packages.resolveActivity(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        if (home != null && home.activityInfo != null) ignored.add(home.activityInfo.packageName);

        Coordinator coordinator=((Lang)context.getApplicationContext()).getCoordinator();
        Timeline timeline = new Timeline(boundaries, ignored, coordinator.exclusions());
        UsageEvents.Event event = new UsageEvents.Event();
        long firstEvent=Long.MAX_VALUE;
        while (events.getNextEvent(event)) {
            firstEvent=Math.min(firstEvent,event.getTimeStamp());
            timeline.event(event.getTimeStamp(), event.getEventType(), event.getPackageName(), event.getClassName());
        }
        timeline.advance(now);

        Map<String, String> labels = new TreeMap<>();
        for (ResolveInfo app : packages.queryIntentActivities(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            String pkg = app.activityInfo.packageName;
            if (!ignored.contains(pkg)) labels.put(pkg, app.loadLabel(packages).toString());
        }
        JSONObject categories=new JSONObject();
        for(String pkg:labels.keySet()){
            try{int category=packages.getApplicationInfo(pkg,0).category;if(category>=0)categories.put(pkg,category);}
            catch(PackageManager.NameNotFoundException ignoredPackage){}
        }
        JSONArray days = new JSONArray();
        for (int i = 1; i < timeline.days.size(); i++) {
            Day day = timeline.days.get(i);
            if (!day.observed) continue;
            try {
                coordinator.getInsights().day(firstDay.plusDays(i).toString(),zone.getId(),
                    firstEvent>boundaries[i],now<boundaries[i+1],Math.min(now,boundaries[i+1]),day.slices);
            } catch (RuntimeException unavailable) {
                coordinator.evidenceUnavailable();
            }
            JSONArray buckets = new JSONArray();
            for (Map.Entry<String, Long> bucket : day.buckets.entrySet()) {
                JSONArray names = new JSONArray();
                for (String pkg : bucket.getKey().split(",")) {
                    names.put(pkg);
                    if (!labels.containsKey(pkg)) {
                        try {
                            labels.put(pkg, packages.getApplicationLabel(packages.getApplicationInfo(pkg, 0)).toString());
                        } catch (PackageManager.NameNotFoundException ignoredPackage) { }
                    }
                }
                buckets.put(new JSONObject().put("packages", names).put("millis", bucket.getValue()));
            }
            days.put(new JSONObject().put("date", firstDay.plusDays(i).toString())
                    .put("partialEnd",now<boundaries[i+1]).put("partialStart",firstEvent>boundaries[i]).put("legacyMillis", day.screenMillis).put("buckets", buckets));
        }
        return new JSONObject().put("days", days).put("labels", new JSONObject(labels)).put("categories",categories);
    }

    static final class Day {
        final JSONArray slices=new JSONArray();
        boolean observed;
        long screenMillis;
        // Aggregate equal sets of foreground apps. Each millisecond belongs to one set.
        final Map<String, Long> buckets = new TreeMap<>();
    }

    static final class Timeline {
        final List<Day> days = new ArrayList<>();
        private final long[] boundaries;
        private final Set<String> ignored;
        private final Map<String, Set<String>> resumed = new HashMap<>();
        private long cursor;
        private int dayIndex;
        private boolean interactive;
        private boolean locked;

        private final ProjectionTimeline exclusions;
        Timeline(long[] boundaries, Set<String> ignored) {
            this(boundaries,ignored,new ProjectionTimeline(java.util.Collections.emptyList()));
        }
        Timeline(long[] boundaries, Set<String> ignored, ProjectionTimeline exclusions) {
            this.exclusions=exclusions;
            this.boundaries = boundaries;
            this.ignored = ignored;
            this.cursor = boundaries[0];
            for (int i = 1; i < boundaries.length; i++) days.add(new Day());
        }

        void advance(long at) {
            if (at <= cursor) return;
            String foreground = resumed.isEmpty() ? "" : String.join(",", new TreeSet<>(resumed.keySet()));
            while (cursor < at && dayIndex < days.size()) {
                long boundary = boundaries[dayIndex + 1];
                long end = Math.min(at, boundary);
                if (interactive && !locked) {
                    Day day = days.get(dayIndex);
                    day.observed = true;
                    long elapsed = exclusions.countedMillis(cursor,end);
                    day.screenMillis += elapsed;
                    if (elapsed>0 && !foreground.isEmpty()) {
                        day.buckets.merge(foreground,elapsed,Long::sum);
                        if(elapsed==end-cursor)day.slices.put(new JSONArray().put(cursor).put(end).put(foreground));
                        else for(ProjectionSpan part:exclusions.retained(cursor,end))
                            day.slices.put(new JSONArray().put(part.getStart()).put(part.getEnd()).put(foreground));
                    }
                }
                cursor = end;
                if (cursor == boundary) dayIndex++;
            }
        }

        void event(long at, int type, String pkg, String activity) {
            switch (type) {
                case UsageEvents.Event.SCREEN_INTERACTIVE:
                case UsageEvents.Event.SCREEN_NON_INTERACTIVE:
                case UsageEvents.Event.KEYGUARD_SHOWN:
                case UsageEvents.Event.KEYGUARD_HIDDEN:
                case UsageEvents.Event.DEVICE_SHUTDOWN:
                case UsageEvents.Event.DEVICE_STARTUP:
                    advance(at);
                    if (dayIndex < days.size()) days.get(dayIndex).observed = true;
                    if (type == UsageEvents.Event.SCREEN_INTERACTIVE) interactive = true;
                    if (type == UsageEvents.Event.SCREEN_NON_INTERACTIVE) interactive = false;
                    if (type == UsageEvents.Event.KEYGUARD_SHOWN) locked = true;
                    if (type == UsageEvents.Event.KEYGUARD_HIDDEN) locked = false;
                    if (type == UsageEvents.Event.DEVICE_SHUTDOWN || type == UsageEvents.Event.DEVICE_STARTUP) {
                        resumed.clear();
                        interactive = false;
                        locked = false;
                    }
                    break;
                case UsageEvents.Event.ACTIVITY_RESUMED:
                case UsageEvents.Event.ACTIVITY_PAUSED:
                    if (pkg == null || ignored.contains(pkg)) return;
                    advance(at);
                    if (type == UsageEvents.Event.ACTIVITY_RESUMED) {
                        resumed.computeIfAbsent(pkg, key -> new HashSet<>()).add(activity);
                    } else {
                        Set<String> activities = resumed.get(pkg);
                        if (activities != null) {
                            activities.remove(activity);
                            if (activities.isEmpty()) resumed.remove(pkg);
                        }
                    }
                    break;
                default:
                    break;
            }
        }
    }

    private ScreenUsage() { }
}
