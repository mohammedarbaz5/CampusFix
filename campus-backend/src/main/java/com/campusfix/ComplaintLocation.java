package com.campusfix;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;
import java.util.regex.Pattern;

record ComplaintLocation(String buildingId, String floorId, String room, String landmark) {
    private static final Map<String,String> SITES=Map.of(
        "FIRST_YEAR_BLOCK","First Year Block", "MAIN_BLOCK","Main Block",
        "CANTEEN","Canteen", "MASJID_HALL","Masjid Hall");
    private static final Map<String,String> FLOORS=Map.of(
        "GROUND_FLOOR","Ground Floor", "FIRST_FLOOR","First Floor",
        "SECOND_FLOOR","Second Floor", "THIRD_FLOOR","Third Floor");
    private static final Pattern ROOM=Pattern.compile("[A-Za-z0-9]+(?:[-/][A-Za-z0-9]+)*");
    private static final Set<String> FIELDS=Set.of("buildingId","floorId","room","landmark");

    static ComplaintLocation validate(ObjectNode location) {
        if (location==null) throw ApiError.bad("Select a campus location.");
        location.fields().forEachRemaining(entry -> {
            var value=entry.getValue();
            if (!FIELDS.contains(entry.getKey()) || !(value.isNull() || value.isTextual()))
                throw ApiError.bad("Check the campus location fields.");
        });
        String building=location.path("buildingId").asText("");
        if (!SITES.containsKey(building)) throw ApiError.bad("Select a listed campus location.");
        String floor=location.path("floorId").asText(null);
        String room=location.path("room").asText(null);
        if (isBlock(building)) {
            if (floor==null || !FLOORS.containsKey(floor)) throw ApiError.bad("Select a listed floor.");
            if (room==null || room.strip().length()>32 || !ROOM.matcher(room.strip()).matches())
                throw ApiError.bad("Enter a valid room number of up to 32 letters or digits with optional hyphens or slashes.");
            room=room.strip().toUpperCase(Locale.ROOT);
        } else if (floor!=null || room!=null) {
            throw ApiError.bad("Floor and room do not apply to this campus location.");
        }
        String details=location.path("landmark").asText("").strip();
        if (details.length()>150 || details.chars().anyMatch(Character::isISOControl))
            throw ApiError.bad("Enter up to 150 characters of location details on one line.");
        return new ComplaintLocation(building,floor,room,details.isEmpty()?null:details);
    }

    static boolean isBlock(String site) {
        return "FIRST_YEAR_BLOCK".equals(site) || "MAIN_BLOCK".equals(site);
    }

    // Reads also accept the old free-text building, floor, room and landmark fields.
    static String display(JsonNode location) {
        if (location.isTextual()) return location.asText();
        String site=location.path("buildingId").asText(null);
        if (site==null || !SITES.containsKey(site))
            site=location.path("buildingName").asText(location.path("building").asText(site));
        return display(site,location.path("floorId").asText(location.path("floor").asText(null)),
            location.path("room").asText(location.path("roomId").asText(null)),location.path("landmark").asText(null));
    }

    static String display(String site,String floor,String room,String details) {
        var parts=new StringJoiner(" — ");
        boolean known=site!=null && SITES.containsKey(site);
        if (site!=null && !site.isBlank()) parts.add(SITES.getOrDefault(site,site));
        if (!known || isBlock(site)) {
            if (floor!=null && !floor.isBlank()) parts.add(FLOORS.getOrDefault(floor,floor));
            if (room!=null && !room.isBlank()) parts.add(known?"Room "+room:room);
        }
        if (details!=null && !details.isBlank()) parts.add(details);
        return parts.toString();
    }
}
