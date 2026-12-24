package com.paul.work_order_backend.ticket;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.support.BaseIntegrationIT;
import com.paul.work_order_backend.support.WoApi;
import com.paul.work_order_backend.support.WoApi.Actor;
import com.paul.work_order_backend.support.WoApi.Reply;
import com.paul.work_order_backend.entity.WoStatus;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

/**
 * Q31: every command × state × actor over HTTP, against the table of docs/wo-be/05-STATE-MACHINE.md section 2.
 * The request itself is always valid, so only the actor or the state can be the reason of a refusal.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TransitionMatrixIT extends BaseIntegrationIT {

    enum Who { ADMIN, CD, OWNER, OTHER_FT }

    /** Path, body after expectedVersion, and the roles SecurityConfig and file 04 let through. */
    enum Cmd {
        T04("assign", "\"ftUserId\":$FT", Set.of(Who.CD)),
        T05("reject", "\"reason\":\"Lý do\"", Set.of(Who.CD, Who.OWNER, Who.OTHER_FT)),
        T06("accept", "", Set.of(Who.OWNER, Who.OTHER_FT)),
        T07("pause", "\"reason\":\"Lý do\"", Set.of(Who.OWNER, Who.OTHER_FT)),
        T08("resume", "", Set.of(Who.OWNER, Who.OTHER_FT)),
        T09("evidence-upload-urls", "\"files\":[{\"contentType\":\"image/jpeg\",\"sizeBytes\":10}]", Set.of(Who.OWNER, Who.OTHER_FT)),
        T10("complete", "\"description\":\"Xong\"", Set.of(Who.OWNER, Who.OTHER_FT)),
        T11_OK("approve", "\"decision\":\"ok\"", Set.of(Who.CD)),
        T11_NOT_OK("approve", "\"decision\":\"not_ok\",\"reason\":\"Lý do\",\"ftUserId\":$FT", Set.of(Who.CD));

        private final String path;
        private final String rest;
        private final Set<Who> roles;

        Cmd(String path, String rest, Set<Who> roles) {
            this.path = path;
            this.rest = rest;
            this.roles = roles;
        }
    }

    private record Move(Who who, WoStatus from, Cmd cmd) {
    }

    /** What an allowed command leads to; {@code action} is null when nothing is written. */
    private record Result(WoStatus to, String action, String push) {
    }

    /** S02–S10 of file 05, plus T09, which is allowed only IN_PROGRESS and writes nothing. S01 has no state before it. */
    private static final Map<Move, Result> ALLOWED = new LinkedHashMap<>();

    static {
        allow(Who.CD, WoStatus.WAITING_CD, Cmd.T04, WoStatus.WAITING_FT, "ASSIGNED", "ASSIGNED");
        allow(Who.CD, WoStatus.WAITING_CD, Cmd.T05, WoStatus.REJECTED_BY_CD, "CD_REJECTED", null);
        allow(Who.OWNER, WoStatus.WAITING_FT, Cmd.T05, WoStatus.WAITING_CD, "FT_REJECTED", null);
        allow(Who.OWNER, WoStatus.WAITING_FT, Cmd.T06, WoStatus.IN_PROGRESS, "ACCEPTED", null);
        allow(Who.OWNER, WoStatus.IN_PROGRESS, Cmd.T07, WoStatus.PAUSED, "PAUSED", null);
        allow(Who.OWNER, WoStatus.PAUSED, Cmd.T08, WoStatus.IN_PROGRESS, "RESUMED", null);
        allow(Who.OWNER, WoStatus.IN_PROGRESS, Cmd.T09, WoStatus.IN_PROGRESS, null, null);
        allow(Who.OWNER, WoStatus.IN_PROGRESS, Cmd.T10, WoStatus.PENDING_APPROVAL, "COMPLETED", null);
        allow(Who.CD, WoStatus.PENDING_APPROVAL, Cmd.T11_NOT_OK, WoStatus.WAITING_FT, "REASSIGNED", "REASSIGNED");
        allow(Who.CD, WoStatus.PENDING_APPROVAL, Cmd.T11_OK, WoStatus.CLOSED, "APPROVED", "CLOSED");
    }

    private static void allow(Who who, WoStatus from, Cmd cmd, WoStatus to, String action, String push) {
        ALLOWED.put(new Move(who, from, cmd), new Result(to, action, push));
    }

    private final Map<WoStatus, Long> shared = new EnumMap<>(WoStatus.class);
    private final Map<Who, Actor> actors = new EnumMap<>(Who.class);
    private WoApi api;

    @BeforeAll
    void createOneTicketPerState(@Autowired ApplicationContext app) throws Exception {
        api = new WoApi(port, app);
        actors.put(Who.ADMIN, api.admin());
        actors.put(Who.CD, api.cd());
        actors.put(Who.OWNER, api.newFtWithDevice("owner"));
        actors.put(Who.OTHER_FT, api.newFtWithDevice("other"));
        for (WoStatus s : WoStatus.values()) {
            shared.put(s, ticketIn(s));
        }
    }

    @AfterAll
    void removePeople() {
        api.close();
    }

    static Stream<Arguments> statesAndActors() {
        return Stream.of(WoStatus.values()).flatMap(s -> Stream.of(Who.values()).map(w -> Arguments.of(s, w)));
    }

    @ParameterizedTest(name = "q31 {0} by {1}")
    @MethodSource("statesAndActors")
    void q31_everyCommandOutsideTheTableIsRefusedAndWritesNothing(WoStatus state, Who who) throws Exception {
        long id = shared.get(state);
        long version = api.count("SELECT version FROM work_orders WHERE id = ?", id);
        String before = api.state(id);
        assertThat(before).startsWith(version + "|" + state + "|");
        SoftAssertions soft = new SoftAssertions();
        for (Cmd cmd : Cmd.values()) {
            if (ALLOWED.containsKey(new Move(who, state, cmd))) {
                continue;
            }
            Reply r = run(who, id, cmd, version);
            soft.assertThat(r.status() + " " + r.code()).as(cmd + " by " + who + " in " + state).isEqualTo(refusal(who, state, cmd));
            soft.assertThat(r.json().path("currentVersion").isNull()).as(cmd + ": no version shown").isTrue();
            soft.assertThat(api.state(id)).as(cmd + " by " + who + " in " + state + ": nothing written").isEqualTo(before);
        }
        soft.assertAll();
    }

    /** Role first, then ownership, then state. WAITING_CD and REJECTED_BY_CD have no FT, so every FT is a stranger there. */
    private static String refusal(Who who, WoStatus state, Cmd cmd) {
        if (!cmd.roles.contains(who)) {
            return "403 FORBIDDEN";
        }
        boolean hasFt = state != WoStatus.WAITING_CD && state != WoStatus.REJECTED_BY_CD;
        if (who == Who.OTHER_FT || who == Who.OWNER && !hasFt) {
            return "404 NOT_FOUND";
        }
        return "409 INVALID_STATE";
    }

    @Test
    void q31_everyRowOfTheTableIsAcceptedAndWritesOneEvent() throws Exception {
        SoftAssertions soft = new SoftAssertions();
        for (Map.Entry<Move, Result> row : ALLOWED.entrySet()) {
            Move m = row.getKey();
            Result expected = row.getValue();
            long id = ticketIn(m.from());
            long version = api.count("SELECT version FROM work_orders WHERE id = ?", id);
            List<String> actions = api.actions(id);
            List<String> pushes = api.pushes(id);
            Reply r = run(m.who(), id, m.cmd(), version);
            soft.assertThat(r.status()).as(m + " " + r.code()).isEqualTo(200);
            List<String> added = api.actions(id).subList(actions.size(), api.actions(id).size());
            soft.assertThat(added).as(m + ": events").isEqualTo(expected.action() == null ? List.of() : List.of(expected.action()));
            List<String> sent = api.pushes(id).subList(pushes.size(), api.pushes(id).size());
            soft.assertThat(sent).as(m + ": pushes").isEqualTo(expected.push() == null ? List.of()
                    : List.of(expected.push() + ":" + actors.get(Who.OWNER).id()));
            soft.assertThat(api.state(id)).as(m + ": version and state")
                    .startsWith((version + (expected.action() == null ? 0 : 1)) + "|" + expected.to() + "|");
        }
        soft.assertAll();
    }

    private Reply run(Who who, long id, Cmd cmd, long version) throws Exception {
        return api.command(actors.get(who), id, cmd.path, version, cmd.rest.replace("$FT", "" + actors.get(Who.OWNER).id()));
    }

    /** Reaches each state through the API; all but WAITING_CD and REJECTED_BY_CD belong to OWNER. */
    private long ticketIn(WoStatus state) throws Exception {
        Actor cd = actors.get(Who.CD);
        Actor owner = actors.get(Who.OWNER);
        return switch (state) {
            case WAITING_CD -> api.newTicket(null);
            case WAITING_FT -> api.newTicket(owner);
            case IN_PROGRESS -> api.acceptedTicket(owner);
            case PAUSED -> after(api.acceptedTicket(owner), owner, Cmd.T07, 3);
            case PENDING_APPROVAL -> api.submittedTicket(owner);
            case CLOSED -> after(api.submittedTicket(owner), cd, Cmd.T11_OK, 4);
            case REJECTED_BY_CD -> after(api.newTicket(null), cd, Cmd.T05, 1);
        };
    }

    private long after(long id, Actor who, Cmd cmd, long version) throws Exception {
        api.command(who, id, cmd.path, version, cmd.rest).ok(200);
        return id;
    }
}
