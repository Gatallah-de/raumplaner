package dev.raumplaner.room;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItems;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dev.raumplaner.support.IntegrationTest;
import dev.raumplaner.user.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.ResultActions;

class RoomIntegrationTest extends IntegrationTest {

    private RequestPostProcessor admin;
    private RequestPostProcessor student;
    private RequestPostProcessor staff;

    @BeforeEach
    void users() {
        admin = user(principal(createUser("admin@example.com", "admin password", Role.ADMIN)));
        student = user(principal(createUser("student@example.com", "student password", Role.STUDENT)));
        staff = user(principal(createUser("staff@example.com", "staff password", Role.STAFF)));
    }

    private static String roomJson(String name, int capacity, String type, String equipment) {
        return """
                {"name": "%s", "building": "Main", "capacity": %d, "type": "%s", "equipment": [%s]}
                """.formatted(name, capacity, type, equipment);
    }

    private ResultActions createRoom(String json) throws Exception {
        return mvc.perform(post("/api/admin/rooms")
                .with(admin)
                .with(xsrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private long createRoomId(String name) throws Exception {
        String body = createRoom(roomJson(name, 30, "SEMINAR", ""))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    @Test
    void equipmentListComesFromTheMigration() throws Exception {
        mvc.perform(get("/api/equipment").with(student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", hasItems("PROJECTOR", "WHITEBOARD", "VIDEO_CONFERENCE")));
    }

    @Test
    void anonymousUsersSeeNothing() throws Exception {
        mvc.perform(get("/api/rooms")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/equipment")).andExpect(status().isUnauthorized());
    }

    @Nested
    class Create {

        @Test
        void adminCreatesRoomWithEquipment() throws Exception {
            String location = createRoom(roomJson(
                            "A-101", 40, "LECTURE", """
                            {"code": "PROJECTOR"}, {"code": "WHITEBOARD", "quantity": 2}"""))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.name").value("A-101"))
                    .andExpect(jsonPath("$.active").value(true))
                    .andExpect(jsonPath("$.equipment[*].code", contains("PROJECTOR", "WHITEBOARD")))
                    .andExpect(jsonPath("$.equipment[1].quantity").value(2))
                    .andReturn()
                    .getResponse()
                    .getHeader("Location");

            mvc.perform(get(location).with(student))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.capacity").value(40))
                    .andExpect(jsonPath("$.type").value("LECTURE"));
        }

        @Test
        void roomNamesAreUniqueIgnoringCase() throws Exception {
            createRoomId("A-101");

            createRoom(roomJson("a-101", 10, "SEMINAR", ""))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("ROOM_NAME_TAKEN"));
        }

        @Test
        void reportsInvalidFields() throws Exception {
            createRoom("""
                            {"name": " ", "building": "Main", "capacity": 0}
                            """)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("name", "capacity", "type")));
        }

        @Test
        void unknownRoomTypeIsAValidationError() throws Exception {
            createRoom(roomJson("A-101", 10, "GYM", ""))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.errors[0].field").value("type"));
        }

        @Test
        void unknownAndRepeatedEquipmentCodesAreValidationErrors() throws Exception {
            createRoom(roomJson("A-101", 10, "SEMINAR", """
                            {"code": "PROJECTOR"}, {"code": "TELEPORTER"}, {"code": "PROJECTOR"}"""))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.errors[*].field", contains("equipment[1].code", "equipment[2].code")));
        }

        @Test
        void databaseRejectsInvalidCapacityEvenWithoutTheApi() {
            assertThatThrownBy(() -> jdbc.update(
                            "INSERT INTO rooms (name, building, capacity, type) VALUES ('X', 'Main', 0, 'SEMINAR')"))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
    }

    @Nested
    class Update {

        @Test
        void replacesFieldsAndEquipment() throws Exception {
            long id = createRoomId("A-101");

            mvc.perform(put("/api/admin/rooms/" + id)
                            .with(admin)
                            .with(xsrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(roomJson("A-101 (renovated)", 25, "LAB", """
                                    {"code": "PC_WORKSTATIONS", "quantity": 24}""")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("A-101 (renovated)"))
                    .andExpect(jsonPath("$.type").value("LAB"))
                    .andExpect(jsonPath("$.equipment[*].code", contains("PC_WORKSTATIONS")))
                    .andExpect(jsonPath("$.equipment[0].quantity").value(24));
        }

        @Test
        void mayKeepItsOwnNameButNotTakeAnother() throws Exception {
            long id = createRoomId("A-101");
            createRoomId("B-202");

            mvc.perform(put("/api/admin/rooms/" + id)
                            .with(admin)
                            .with(xsrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(roomJson("a-101", 30, "SEMINAR", "")))
                    .andExpect(status().isOk());

            mvc.perform(put("/api/admin/rooms/" + id)
                            .with(admin)
                            .with(xsrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(roomJson("B-202", 30, "SEMINAR", "")))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("ROOM_NAME_TAKEN"));
        }

        @Test
        void unknownRoomIs404() throws Exception {
            mvc.perform(put("/api/admin/rooms/999")
                            .with(admin)
                            .with(xsrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(roomJson("A-101", 30, "SEMINAR", "")))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ROOM_NOT_FOUND"));
        }
    }

    @Nested
    class Deactivate {

        @Test
        void hidesTheRoomFromEveryoneButAdminsUntilReactivated() throws Exception {
            long id = createRoomId("A-101");
            createRoomId("B-202");

            mvc.perform(delete("/api/admin/rooms/" + id).with(admin).with(xsrf()))
                    .andExpect(status().isNoContent());

            mvc.perform(get("/api/rooms").with(student))
                    .andExpect(jsonPath("$[*].name", contains("B-202")));
            mvc.perform(get("/api/rooms/" + id).with(student))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ROOM_NOT_FOUND"));
            mvc.perform(get("/api/rooms/" + id).with(admin))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.active").value(false));
            mvc.perform(get("/api/admin/rooms").with(admin))
                    .andExpect(jsonPath("$[*].name", contains("A-101", "B-202")));

            mvc.perform(post("/api/admin/rooms/" + id + "/reactivate").with(admin).with(xsrf()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.active").value(true));
            mvc.perform(get("/api/rooms").with(student))
                    .andExpect(jsonPath("$[*].name", contains("A-101", "B-202")));
        }

        @Test
        void unknownRoomIs404() throws Exception {
            mvc.perform(delete("/api/admin/rooms/999").with(admin).with(xsrf()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ROOM_NOT_FOUND"));
        }
    }

    @Nested
    class Access {

        @Test
        void studentsAndStaffCannotManageRooms() throws Exception {
            long id = createRoomId("A-101");

            for (RequestPostProcessor who : new RequestPostProcessor[] {student, staff}) {
                mvc.perform(get("/api/admin/rooms").with(who)).andExpect(status().isForbidden());
                mvc.perform(post("/api/admin/rooms")
                                .with(who)
                                .with(xsrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(roomJson("C-303", 10, "SEMINAR", "")))
                        .andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
                mvc.perform(put("/api/admin/rooms/" + id)
                                .with(who)
                                .with(xsrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(roomJson("A-101", 10, "SEMINAR", "")))
                        .andExpect(status().isForbidden());
                mvc.perform(delete("/api/admin/rooms/" + id).with(who).with(xsrf()))
                        .andExpect(status().isForbidden());
            }
            mvc.perform(get("/api/rooms/" + id).with(student)).andExpect(jsonPath("$.active").value(true));
        }

        @Test
        void anonymousGets401OnAdminRoutes() throws Exception {
            mvc.perform(post("/api/admin/rooms")
                            .with(xsrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(roomJson("C-303", 10, "SEMINAR", "")))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string("Content-Type", MediaType.APPLICATION_PROBLEM_JSON_VALUE));
        }
    }
}
