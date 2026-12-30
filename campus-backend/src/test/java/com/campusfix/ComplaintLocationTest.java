package com.campusfix;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

class ComplaintLocationTest {
    private final ObjectMapper json = new ObjectMapper();

    private ObjectNode block() {
        return json.createObjectNode().put("buildingId","MAIN_BLOCK").put("floorId","FIRST_FLOOR").put("room"," b-12/a ");
    }

    @Test void normalizesRoomsAndAllowsAllBlockFloors() {
        for (String site : List.of("FIRST_YEAR_BLOCK","MAIN_BLOCK")) {
            for (String floor : List.of("GROUND_FLOOR","FIRST_FLOOR","SECOND_FLOOR","THIRD_FLOOR")) {
                var location = ComplaintLocation.validate(block().put("buildingId",site).put("floorId",floor)
                    .put("landmark","  Near the window  "));
                assertThat(location).isEqualTo(new ComplaintLocation(site,floor,"B-12/A","Near the window"));
            }
        }
        assertThat(ComplaintLocation.display(json.valueToTree(ComplaintLocation.validate(block()))))
            .isEqualTo("Main Block — First Floor — Room B-12/A");
    }

    @Test void rejectsUnknownOrIncompleteLocations() {
        assertThatThrownBy(() -> ComplaintLocation.validate(null)).isInstanceOf(ResponseStatusException.class);
        for (var invalid : List.of(json.createObjectNode(), block().put("buildingId","elsewhere"),
            block().put("floorId","Fourth Floor"),block().putNull("floorId"),block().put("room","  "),
            block().put("room","1--2"),block().put("room","x".repeat(33)),block().put("room",123),
            block().put("landmark","line\nbreak"),block().put("landmark","x".repeat(151)),
            block().put("untrusted","value"),block().put("buildingId","CANTEEN"),
            json.createObjectNode().put("buildingId","MASJID_HALL").put("room","1"))) {
            assertThatThrownBy(() -> ComplaintLocation.validate(invalid)).isInstanceOf(ResponseStatusException.class);
        }
    }

    @Test void standaloneSitesAndLegacyReportsHaveReadableLabels() {
        var site = ComplaintLocation.validate(json.createObjectNode().put("buildingId","MASJID_HALL").put("landmark","East door"));
        assertThat(site.floorId()).isNull();
        assertThat(site.room()).isNull();
        assertThat(ComplaintLocation.display(json.valueToTree(site))).isEqualTo("Masjid Hall — East door");
        assertThat(ComplaintLocation.display(json.createObjectNode().put("building","Library").put("floor","Level 1")
            .put("room","Reading hall"))).isEqualTo("Library — Level 1 — Reading hall");
    }
}
