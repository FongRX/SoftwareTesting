package uk.ac.ed.acp.cw2;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.closeTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AcpCw2ApplicationTests {

    @Autowired
    MockMvc mvc;
    @Test
    @DisplayName("GET /actuator/health -> OK")
    void actuatorHealth_up() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    @DisplayName("GET /api/v1/uid -> OK")
    void uid_plain() throws Exception {
        mvc.perform(get("/api/v1/uid"))
                .andExpect(status().isOk())
                .andExpect(content().string("s2568597"));
    }

    @Test
    @DisplayName("POST /api/v1/distanceTo -> OK")
    void distanceTo_ok() throws Exception {
        String json = """
      {"position1":{"lng":0.0,"lat":0.0},"position2":{"lng":3.0,"lat":4.0}}
    """;
        mvc.perform(post("/api/v1/distanceTo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$", closeTo(5.0, 1e-12)));
    }
    @Test
    @DisplayName("POST /api/v1/distanceTo -> OK, extreme Lng Lat")
    void distanceTo_okExtremeLngLat() throws Exception {
        String json = """
      {"position1":{"lng":-180.0,"lat":-90.0},"position2":{"lng":180.0,"lat":90.0}}
    """;
        mvc.perform(post("/api/v1/distanceTo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
    }
    @Test
    @DisplayName("POST /api/v1/distanceTo -> OK, ignore extra parameter")
    void distanceTo_okExtraParameter() throws Exception {
        String json = """
      {"position1":{"lng":0.0,"lat":0.0},"position2":{"lng":3.0,"lat":4.0}, "extra": "nothing important"}
    """;
        mvc.perform(post("/api/v1/distanceTo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$", closeTo(5.0, 1e-12)));
    }
    @Test
    @DisplayName("POST /api/v1/distanceTo -> OK, last value wins (duplicate key)")
    void distanceTo_okDuplicate() throws Exception {
        String json = """
      {"position1":{"lng":0.0,"lat":0.0},"position2":{"lng":999.0,"lat":999.0}, "position2":{"lng":3.0,"lat":4.0}}
    """;
        mvc.perform(post("/api/v1/distanceTo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$", closeTo(5.0, 1e-12)));
    }


    @Test
    @DisplayName("POST /api/v1/distanceTo -> Bad request, invalid lng lat")
    void distanceTo_invalidLngLat() throws Exception {
        String bad = """
      {"position1":{"lng":181.0,"lat":0.0},"position2":{"lng":3.0,"lat":4.0}}
    """;
        mvc.perform(post("/api/v1/distanceTo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bad))
                .andExpect(status().isBadRequest());
    }
    @Test
    @DisplayName("POST /api/v1/distanceTo -> Bad request, missing required parameters")
    void distanceTo_missingParameters() throws Exception {
        String bad = """
      {"position2":{"lng":3.0,"lat":4.0}}
    """;
        mvc.perform(post("/api/v1/distanceTo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bad))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("POST /api/v1/isCloseTo -> OK, return true")
    void isCloseTo_okTrue() throws Exception {
        String json = """
      {"position1":{"lng":0.0,"lat":0.0},"position2":{"lng":0.0,"lat":0.00014}}
    """;
        mvc.perform(post("/api/v1/isCloseTo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().string("true"));
    }

    @Test
    @DisplayName("POST /api/v1/isCloseTo -> OK, return false")
    void isCloseTo_okFalse() throws Exception {
        String json = """
      {"position1":{"lng":0.0,"lat":0.0},"position2":{"lng":0.0,"lat":0.00015}}
    """;
        mvc.perform(post("/api/v1/isCloseTo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().string("false"));
    }
    @Test
    @DisplayName("POST /api/v1/isCloseTo -> OK, return false (higher magnitude)")
    void isCloseTo_okFalseHigherMagnitude() throws Exception {
        String json = """
      {"position1":{"lng":10.0,"lat":10.0},"position2":{"lng":10.0,"lat":10.00015}}
    """;
        mvc.perform(post("/api/v1/isCloseTo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().string("false"));
    }
    @Test
    @DisplayName("POST /api/v1/isCloseTo -> OK, Bad request, invalid lng lat")
    void isCloseTo_invalidLngLat() throws Exception {
        String json = """
      {"position1":{"lng":999.0,"lat":0.0},"position2":{"lng":0.0,"lat":-999}}
    """;
        mvc.perform(post("/api/v1/isCloseTo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("POST /api/v1/nextPosition -> OK")
    void nextPosition_ok() throws Exception {
        String body = """
      {"start":{"lng":10.0,"lat":10.0},"angle": 90.0}
    """;
        mvc.perform(post("/api/v1/nextPosition")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.lng", closeTo(10.0, 1e-12)))
                .andExpect(jsonPath("$.lat", closeTo(10.00015, 1e-12)));
    }
    @Test
    @DisplayName("POST /api/v1/nextPosition -> OK, last value wins (duplicate key)")
    void nextPosition_okDuplicate() throws Exception {
        String body = """
      {"start":{"lng":10.0,"lat":10.0},"angle": 180.0, "angle": 90.0}
    """;
        mvc.perform(post("/api/v1/nextPosition")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.lng", closeTo(10.0, 1e-12)))
                .andExpect(jsonPath("$.lat", closeTo(10.00015, 1e-12)));
    }
    @Test
    @DisplayName("POST /api/v1/nextPosition -> OK, ignore extra parameter")
    void nextPosition_okExtraParameter() throws Exception {
        String body = """
      {"start":{"lng":10.0,"lat":10.0},"angle": 180.0, "extra": 90.0, "angle": 90.0}
    """;
        mvc.perform(post("/api/v1/nextPosition")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.lng", closeTo(10.0, 1e-12)))
                .andExpect(jsonPath("$.lat", closeTo(10.00015, 1e-12)));
    }

    @Test
    @DisplayName("POST /api/v1/nextPosition -> Bad request, invalid angle")
    void nextPosition_invalidAngle() throws Exception {
        String bad = """
      {"start":{"lng":-3.19,"lat":55.95},"angle": 360.0}
    """;
        mvc.perform(post("/api/v1/nextPosition")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bad))
                .andExpect(status().isBadRequest());
    }
    @Test
    @DisplayName("POST /api/v1/nextPosition -> Bad request, missing angle")
    void nextPosition_missingAngle() throws Exception {
        String bad = """
      {"start":{"lng":-3.19,"lat":55.95}}
    """;
        mvc.perform(post("/api/v1/nextPosition")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bad))
                .andExpect(status().isBadRequest());
    }
    @Test
    @DisplayName("POST /api/v1/nextPosition -> Bad request, missing start")
    void nextPosition_missingStart() throws Exception {
        mvc.perform(post("/api/v1/nextPosition")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"angle\":90.0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("POST /api/v1/isInRegion -> OK, inside return true")
    void isInRegion_returnsTrueInside() throws Exception {
        String json = """
          {"position":{"lng":1.0,"lat":1.0},
           "region":{
           "name": "central",
           "vertices": [
             {"lng":0.0,"lat":0.0},
             {"lng":2.0,"lat":0.0},
             {"lng":2.0,"lat":2.0},
             {"lng":0.0,"lat":2.0},
             {"lng":0.0,"lat":0.0}
           ]}}
        """;

        mvc.perform(post("/api/v1/isInRegion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().string("true"));
    }
    @Test
    @DisplayName("POST /api/v1/isInRegion -> OK, on border return true")
    void isInRegion_returnsTrueOnBorder() throws Exception {
        String json = """
          {"position":{"lng":1.0,"lat":2.0},
           "region":{
           "name": "central",
           "vertices": [
             {"lng":0.0,"lat":0.0},
             {"lng":2.0,"lat":0.0},
             {"lng":2.0,"lat":2.0},
             {"lng":0.0,"lat":2.0},
             {"lng":0.0,"lat":0.0}
           ]}}
        """;

        mvc.perform(post("/api/v1/isInRegion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().string("true"));
    }
    @Test
    @DisplayName("POST /api/v1/isInRegion -> OK, on vertex return true")
    void isInRegion_returnsTrueOnVertex() throws Exception {
        String json = """
          {"position":{"lng":2.0,"lat":2.0},
           "region":{
           "name": "central",
           "vertices": [
             {"lng":0.0,"lat":0.0},
             {"lng":2.0,"lat":0.0},
             {"lng":2.0,"lat":2.0},
             {"lng":0.0,"lat":2.0},
             {"lng":0.0,"lat":0.0}
           ]}}
        """;

        mvc.perform(post("/api/v1/isInRegion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().string("true"));
    }
    @Test
    @DisplayName("POST /api/v1/isInRegion -> OK, outside return false")
    void isInRegion_returnsFalseOutside() throws Exception {
        String json = """
          {"position":{"lng":3.0,"lat":2.0},
           "region":{
           "name": "central",
           "vertices": [
             {"lng":0.0,"lat":0.0},
             {"lng":2.0,"lat":0.0},
             {"lng":2.0,"lat":2.0},
             {"lng":0.0,"lat":2.0},
             {"lng":0.0,"lat":0.0}
           ]}}
        """;

        mvc.perform(post("/api/v1/isInRegion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().string("false"));
    }

    @Test
    @DisplayName("POST /api/v1/isInRegion -> Bad request, Polygon not closed")
    void isInRegion_polygonNotClosed() throws Exception {
        String json = """
          {"position":{"lng":3.0,"lat":2.0},
           "region":{
           "name": "not closed polygon",
           "vertices": [
             {"lng":0.0,"lat":0.0},
             {"lng":2.0,"lat":0.0},
             {"lng":2.0,"lat":2.0},
             {"lng":1.0,"lat":2.0}
           ]}}
        """;

        mvc.perform(post("/api/v1/isInRegion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest());
    }
    @Test
    @DisplayName("POST /api/v1/isInRegion -> Bad request, not enough vertices to form polygon")
    void isInRegion_notPolygon() throws Exception {
        String json = """
          {"position":{"lng":3.0,"lat":2.0},
           "region":{
           "name": "too few vertices",
           "vertices": [
             {"lng":0.0,"lat":0.0},
             {"lng":2.0,"lat":0.0},
             {"lng":0.0,"lat":0.0}
           ]}}
        """;

        mvc.perform(post("/api/v1/isInRegion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest());
    }
    @Test
    @DisplayName("POST /api/v1/isInRegion -> Bad Request, without region name")
    void isInRegion_withoutRegionName() throws Exception {
        String json = """
          {"position":{"lng":3.0,"lat":2.0},
           "region":{
           "vertices": [
             {"lng":0.0,"lat":0.0},
             {"lng":2.0,"lat":0.0},
             {"lng":2.0,"lat":2.0},
             {"lng":0.0,"lat":2.0},
             {"lng":0.0,"lat":0.0}
           ]}}
        """;

        mvc.perform(post("/api/v1/isInRegion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest());
    }
}