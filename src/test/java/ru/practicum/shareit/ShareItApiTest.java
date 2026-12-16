package ru.practicum.shareit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ShareItApiTest {
    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Test
    void userCrudAndPartialUpdate() throws Exception {
        JsonNode user = createUser();
        long id = user.get("id").asLong();
        mvc.perform(patch("/users/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Updated\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated"))
                .andExpect(jsonPath("$.email").value(user.get("email").asText()));
        mvc.perform(get("/users/{id}", id)).andExpect(status().isOk());
        mvc.perform(get("/users")).andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
        mvc.perform(delete("/users/{id}", id)).andExpect(status().isOk());
        mvc.perform(get("/users/{id}", id)).andExpect(status().isNotFound());
    }

    @Test
    void duplicateEmailIsRejectedWithoutChangingUser() throws Exception {
        JsonNode first = createUser();
        JsonNode second = createUser();
        String emailBody = mapper.createObjectNode()
                .put("name", "Changed").put("email", first.get("email").asText().toUpperCase()).toString();
        mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON).content(emailBody))
                .andExpect(status().isConflict());
        mvc.perform(patch("/users/{id}", second.get("id").asLong())
                        .contentType(MediaType.APPLICATION_JSON).content(emailBody))
                .andExpect(status().isConflict());
        mvc.perform(get("/users/{id}", second.get("id").asLong()))
                .andExpect(jsonPath("$.name").value(second.get("name").asText()))
                .andExpect(jsonPath("$.email").value(second.get("email").asText()));
        mvc.perform(patch("/users/{id}", first.get("id").asLong())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.createObjectNode().put("email", first.get("email").asText()).toString()))
                .andExpect(status().isOk());
    }

    @Test
    void validatesUserInput() throws Exception {
        for (String body : new String[]{"{}", "{\"name\":\"A\"}",
                "{\"name\":\" \",\"email\":\"a@example.org\"}",
                "{\"name\":\"A\",\"email\":\"bad\"}"}) {
            mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        long id = createUser().get("id").asLong();
        mvc.perform(patch("/users/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/users/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bad\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void itemCreationAndPartialUpdatesPreserveFieldsAndOwner() throws Exception {
        long owner = createUser().get("id").asLong();
        JsonNode item = createItem(owner, "Drill", "Concrete tool", true);
        long id = item.get("id").asLong();
        mvc.perform(patch("/items/{id}", id).header("X-Sharer-User-Id", owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":999999,\"name\":\"New drill\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.name").value("New drill"))
                .andExpect(jsonPath("$.description").value("Concrete tool"))
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.owner").doesNotExist());
        mvc.perform(patch("/items/{id}", id).header("X-Sharer-User-Id", owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"available\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.available").value(false));
        mvc.perform(patch("/items/{id}", id).header("X-Sharer-User-Id", owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"description\":\"Updated description\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Updated description"));
        mvc.perform(get("/items/{id}", id)).andExpect(status().isOk());
        mvc.perform(get("/items").header("X-Sharer-User-Id", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
        long other = createUser().get("id").asLong();
        mvc.perform(get("/items").header("X-Sharer-User-Id", other))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void nonOwnerCannotEditItem() throws Exception {
        long owner = createUser().get("id").asLong();
        long other = createUser().get("id").asLong();
        long id = createItem(owner, "Drill", "Tool", true).get("id").asLong();
        mvc.perform(patch("/items/{id}", id).header("X-Sharer-User-Id", other)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Stolen\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/items/{id}", id).header("X-Sharer-User-Id", other))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Drill"));
    }

    @Test
    void searchMatchesNameAndDescriptionIgnoringCaseAndExcludesUnavailable() throws Exception {
        long owner = createUser().get("id").asLong();
        String token = UUID.randomUUID().toString();
        createItem(owner, "Drill " + token, "Tool", true);
        createItem(owner, "Hammer", "Tool " + token, true);
        createItem(owner, "Unavailable " + token, "Tool", false);
        mvc.perform(get("/items/search").param("text", token.toUpperCase()))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/items/search").param("text", ""))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/items/search").param("text", "   "))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/items/search").param("text", UUID.randomUUID().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void validatesItemsAndRequiredOwnerHeader() throws Exception {
        long owner = createUser().get("id").asLong();
        for (String body : new String[]{"{}", "{\"name\":\"A\",\"description\":\"B\"}",
                "{\"name\":\" \",\"description\":\"B\",\"available\":true}",
                "{\"name\":\"A\",\"description\":\" \",\"available\":true}"}) {
            mvc.perform(post("/items").header("X-Sharer-User-Id", owner)
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/items").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"A\",\"description\":\"B\",\"available\":true}"))
                .andExpect(status().isBadRequest());
        long id = createItem(owner, "A", "B", false).get("id").asLong();
        mvc.perform(patch("/items/{id}", id).header("X-Sharer-User-Id", owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\" \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void missingUsersAndItemsReturnNotFound() throws Exception {
        long missing = Long.MAX_VALUE;
        mvc.perform(get("/users/{id}", missing)).andExpect(status().isNotFound());
        mvc.perform(delete("/users/{id}", missing)).andExpect(status().isNotFound());
        mvc.perform(patch("/users/{id}", missing).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Name\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/items/{id}", missing)).andExpect(status().isNotFound());
        mvc.perform(get("/items").header("X-Sharer-User-Id", missing))
                .andExpect(status().isNotFound());
        mvc.perform(post("/items").header("X-Sharer-User-Id", missing)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"A\",\"description\":\"B\",\"available\":true}"))
                .andExpect(status().isNotFound());
        long owner = createUser().get("id").asLong();
        mvc.perform(patch("/items/{id}", missing).header("X-Sharer-User-Id", owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
    }

    private JsonNode createUser() throws Exception {
        String body = mapper.createObjectNode().put("name", "User")
                .put("email", UUID.randomUUID() + "@example.org").toString();
        return mapper.readTree(mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private JsonNode createItem(long owner, String name, String description, boolean available) throws Exception {
        String body = mapper.createObjectNode().put("name", name).put("description", description)
                .put("available", available).toString();
        return mapper.readTree(mvc.perform(post("/items").header("X-Sharer-User-Id", owner)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }
}
