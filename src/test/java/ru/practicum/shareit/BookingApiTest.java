package ru.practicum.shareit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.shareit.booking.Booking;
import ru.practicum.shareit.booking.BookingRepository;
import ru.practicum.shareit.booking.BookingStatus;
import ru.practicum.shareit.item.ItemRepository;
import ru.practicum.shareit.item.model.Item;
import ru.practicum.shareit.user.User;
import ru.practicum.shareit.user.UserRepository;

import javax.sql.DataSource;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BookingApiTest {
    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper mapper;
    @Autowired
    private UserRepository users;
    @Autowired
    private ItemRepository items;
    @Autowired
    private BookingRepository bookings;
    @Autowired
    private DataSource dataSource;
    private User owner;
    private User booker;
    private User outsider;
    private Item item;
    private LocalDateTime now;

    @BeforeEach
    void setUp() {
        owner = user();
        booker = user();
        outsider = user();
        item = items.saveAndFlush(new Item(null, "Drill", "Tool", true, owner));
        now = LocalDateTime.now().withNano(0);
    }

    @Test
    void bookingLifecycleAndAccess() throws Exception {
        JsonNode created = createBooking(item.getId(), booker.getId(), now.plusDays(1), now.plusDays(2));
        long id = created.get("id").asLong();
        assertTrue(id > 0);
        mvc.perform(get("/bookings/{id}", id).header("X-Sharer-User-Id", booker.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.item.id").value(item.getId()))
                .andExpect(jsonPath("$.booker.id").value(booker.getId()));
        mvc.perform(get("/bookings/{id}", id).header("X-Sharer-User-Id", owner.getId()))
                .andExpect(status().isOk());
        mvc.perform(get("/bookings/{id}", id).header("X-Sharer-User-Id", outsider.getId()))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/bookings/{id}", id).param("approved", "true")
                        .header("X-Sharer-User-Id", booker.getId()))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/bookings/{id}", id).param("approved", "false")
                        .header("X-Sharer-User-Id", outsider.getId()))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/bookings/{id}", id).param("approved", "true")
                        .header("X-Sharer-User-Id", Long.MAX_VALUE))
                .andExpect(status().isForbidden());
        mvc.perform(get("/bookings/{id}", id).header("X-Sharer-User-Id", booker.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("WAITING"));
        mvc.perform(patch("/bookings/{id}", id).param("approved", "true")
                        .header("X-Sharer-User-Id", owner.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));
        mvc.perform(patch("/bookings/{id}", id).param("approved", "false")
                        .header("X-Sharer-User-Id", owner.getId()))
                .andExpect(status().isBadRequest());
        long rejected = createBooking(item.getId(), booker.getId(), now.plusDays(3), now.plusDays(4))
                .get("id").asLong();
        mvc.perform(patch("/bookings/{id}", rejected).param("approved", "false")
                        .header("X-Sharer-User-Id", owner.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    void invalidBookingsAreRejected() throws Exception {
        for (String body : new String[]{"{}", body(item.getId(), now.minusDays(2), now.minusDays(1)),
                body(item.getId(), now.plusDays(2), now.plusDays(1)),
                body(item.getId(), now.plusDays(1), now.plusDays(1)),
                "{\"itemId\":1,\"start\":\"bad\"}"}) {
            mvc.perform(post("/bookings").header("X-Sharer-User-Id", booker.getId())
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/bookings").header("X-Sharer-User-Id", owner.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(item.getId(), now.plusDays(1), now.plusDays(2))))
                .andExpect(status().isNotFound());
        item.setAvailable(false);
        items.saveAndFlush(item);
        mvc.perform(post("/bookings").header("X-Sharer-User-Id", booker.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(item.getId(), now.plusDays(1), now.plusDays(2))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listsFilterBothBookerAndOwnerAndSortByStartDescending() throws Exception {
        Booking past = seed(now.minusDays(4), now.minusDays(3), BookingStatus.APPROVED);
        Booking current = seed(now.minusDays(1), now.plusDays(1), BookingStatus.APPROVED);
        Booking future = seed(now.plusDays(2), now.plusDays(3), BookingStatus.WAITING);
        Booking rejected = seed(now.plusDays(4), now.plusDays(5), BookingStatus.REJECTED);
        // A booking belonging to other users must not leak into either list.
        Item otherItem = items.save(new Item(null, "Other", "Tool", true, outsider));
        bookings.saveAndFlush(new Booking(null, now.plusDays(6), now.plusDays(7),
                otherItem, owner, BookingStatus.WAITING));
        for (boolean ownerList : new boolean[]{false, true}) {
            String path = ownerList ? "/bookings/owner" : "/bookings";
            long userId = ownerList ? owner.getId() : booker.getId();
            mvc.perform(get(path).header("X-Sharer-User-Id", userId))
                    .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(4)))
                    .andExpect(jsonPath("$[0].id").value(rejected.getId()))
                    .andExpect(jsonPath("$[3].id").value(past.getId()));
            for (String state : new String[]{"CURRENT", "PAST", "WAITING", "REJECTED"}) {
                long expected = switch (state) {
                    case "CURRENT" -> current.getId();
                    case "PAST" -> past.getId();
                    case "WAITING" -> future.getId();
                    default -> rejected.getId();
                };
                mvc.perform(get(path).header("X-Sharer-User-Id", userId).param("state", state))
                        .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                        .andExpect(jsonPath("$[0].id").value(expected));
            }
            mvc.perform(get(path).header("X-Sharer-User-Id", userId).param("state", "FUTURE"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
            mvc.perform(get(path).header("X-Sharer-User-Id", userId).param("state", "UNKNOWN"))
                    .andExpect(status().isBadRequest());
            mvc.perform(get(path).header("X-Sharer-User-Id", Long.MAX_VALUE))
                    .andExpect(status().isNotFound());
        }
    }

    @Test
    void ownerSeesNearestApprovedBookingsAndOthersDoNot() throws Exception {
        seed(now.minusDays(5), now.minusDays(4), BookingStatus.APPROVED);
        Booking last = seed(now.minusDays(2), now.minusDays(1), BookingStatus.APPROVED);
        Booking next = seed(now.plusDays(2), now.plusDays(3), BookingStatus.APPROVED);
        seed(now.plusDays(4), now.plusDays(5), BookingStatus.APPROVED);
        seed(now.plusHours(1), now.plusDays(1), BookingStatus.WAITING);
        mvc.perform(get("/items/{id}", item.getId()).header("X-Sharer-User-Id", owner.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.lastBooking.id").value(last.getId()))
                .andExpect(jsonPath("$.nextBooking.id").value(next.getId()))
                .andExpect(jsonPath("$.nextBooking.start").exists());
        mvc.perform(get("/items").header("X-Sharer-User-Id", owner.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].lastBooking.id").value(last.getId()))
                .andExpect(jsonPath("$[0].nextBooking.id").value(next.getId()));
        mvc.perform(get("/items/{id}", item.getId()).header("X-Sharer-User-Id", outsider.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.lastBooking").isEmpty())
                .andExpect(jsonPath("$.nextBooking").isEmpty());
    }

    @Test
    void onlyCompletedApprovedBookingAllowsReviewAndReviewsAreVisible() throws Exception {
        postComment(booker.getId(), "Great", 400);
        seed(now.minusDays(4), now.minusDays(3), BookingStatus.REJECTED);
        seed(now.minusDays(1), now.plusDays(1), BookingStatus.APPROVED);
        postComment(booker.getId(), "Great", 400);
        seed(now.minusDays(3), now.minusDays(2), BookingStatus.APPROVED);
        postComment(booker.getId(), " ", 400);
        postComment(outsider.getId(), "Great", 400);
        postComment(booker.getId(), "Great", 200);
        mvc.perform(get("/items/{id}", item.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.comments", hasSize(1)))
                .andExpect(jsonPath("$.comments[0].text").value("Great"))
                .andExpect(jsonPath("$.comments[0].authorName").value(booker.getName()))
                .andExpect(jsonPath("$.comments[0].created").exists());
        mvc.perform(get("/items").header("X-Sharer-User-Id", owner.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].comments", hasSize(1)));
    }

    @Test
    void schemaCanRunRepeatedlyWithoutLosingData() {
        ResourceDatabasePopulator populator = new ResourceDatabasePopulator(new ClassPathResource("schema.sql"));
        populator.execute(dataSource);
        populator.execute(dataSource);
        assertTrue(items.existsById(item.getId()));
    }

    private void postComment(long userId, String text, int expectedStatus) throws Exception {
        mvc.perform(post("/items/{id}/comment", item.getId()).header("X-Sharer-User-Id", userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.createObjectNode().put("text", text).toString()))
                .andExpect(status().is(expectedStatus));
    }

    private User user() {
        return users.saveAndFlush(new User(null, "User", UUID.randomUUID() + "@example.org"));
    }

    private Booking seed(LocalDateTime start, LocalDateTime end, BookingStatus status) {
        return bookings.saveAndFlush(new Booking(null, start, end, item, booker, status));
    }

    private String body(long itemId, LocalDateTime start, LocalDateTime end) {
        return mapper.createObjectNode().put("itemId", itemId).put("start", start.toString())
                .put("end", end.toString()).toString();
    }

    private JsonNode createBooking(long itemId, long userId, LocalDateTime start, LocalDateTime end) throws Exception {
        return mapper.readTree(mvc.perform(post("/bookings").header("X-Sharer-User-Id", userId)
                        .contentType(MediaType.APPLICATION_JSON).content(body(itemId, start, end)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("WAITING"))
                .andReturn().getResponse().getContentAsString());
    }
}
