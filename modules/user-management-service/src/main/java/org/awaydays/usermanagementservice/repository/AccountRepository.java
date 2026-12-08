package org.awaydays.usermanagementservice.repository;

import lombok.RequiredArgsConstructor;

import org.awaydays.usermanagementservice.model.Account;
import org.awaydays.usermanagementservice.model.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class AccountRepository {
    private final JdbcTemplate jdbc;

    public record Row(Account account, UUID subject, String state, String pendingProfile) {}

    public List<Row> list() {
        return jdbc.query("SELECT * FROM account ORDER BY login_key", this::map);
    }

    public Optional<Row> byId(UUID id) {
        return jdbc.query("SELECT * FROM account WHERE id=?", this::map, id).stream().findFirst();
    }

    public Optional<Row> byUsername(String username) {
        return jdbc
                .query(
                        "SELECT * FROM account WHERE login_key=?",
                        this::map,
                        username.toLowerCase(Locale.ROOT))
                .stream()
                .findFirst();
    }

    public Optional<Row> administrator(UUID subject) {
        return jdbc
                .query(
                        "SELECT * FROM account WHERE subject=? AND administrator AND state IN"
                                + " ('ACTIVE','RENAMING')",
                        this::map,
                        subject)
                .stream()
                .findFirst();
    }

    public void reserve(UUID id, Profile p) {
        jdbc.update(
                """
                INSERT INTO account(id,username,login_key,first_name,last_name,job_title,notes,email,administrator,tenant_id,state)
                VALUES (?,?,?,?,?,?,?,?,?,?,'CREATING')
                """,
                id,
                p.username(),
                p.username().toLowerCase(Locale.ROOT),
                p.firstName(),
                p.lastName(),
                p.jobTitle(),
                p.notes(),
                p.email(),
                p.isAdministrator(),
                p.tenantId());
    }

    public void activate(UUID id, UUID subject) {
        jdbc.update(
                "UPDATE account SET subject=?, state='ACTIVE' WHERE id=? AND state='CREATING'",
                subject,
                id);
    }

    public void stageRename(UUID id, Profile desired, String serializedProfile) {
        jdbc.update(
                """
                UPDATE account SET state='RENAMING', login_key=?, pending_profile=?, pending_tenant=?
                WHERE id=? AND state='ACTIVE'
                """,
                desired.username().toLowerCase(Locale.ROOT),
                serializedProfile,
                desired.tenantId(),
                id);
    }

    public void cancelRename(UUID id, String previousUsername) {
        jdbc.update(
                """
                UPDATE account SET state='ACTIVE', login_key=?, pending_profile=NULL, pending_tenant=NULL
                WHERE id=? AND state='RENAMING'
                """,
                previousUsername.toLowerCase(Locale.ROOT),
                id);
    }

    public List<Row> unfinishedChanges() {
        return jdbc.query(
                "SELECT * FROM account WHERE state IN ('RENAMING','DELETING')", this::map);
    }

    public void edit(UUID id, Profile p) {
        jdbc.update(
                """
                UPDATE account SET username=?,login_key=?,first_name=?,last_name=?,job_title=?,notes=?,
                email=?,administrator=?,tenant_id=?,state='ACTIVE',pending_profile=NULL,pending_tenant=NULL WHERE id=? AND state IN ('ACTIVE','RENAMING')
                """,
                p.username(),
                p.username().toLowerCase(Locale.ROOT),
                p.firstName(),
                p.lastName(),
                p.jobTitle(),
                p.notes(),
                p.email(),
                p.isAdministrator(),
                p.tenantId(),
                id);
    }

    public void markDeleting(UUID id) {
        jdbc.update("UPDATE account SET state='DELETING' WHERE id=?", id);
    }

    public void remove(UUID id) {
        jdbc.update("DELETE FROM account WHERE id=?", id);
    }

    private Row map(ResultSet rs, int index) throws SQLException {
        var roles =
                rs.getBoolean("administrator")
                        ? Set.of(Profile.Role.SYSTEM_ADMINISTRATOR)
                        : Set.<Profile.Role>of();
        Profile profile =
                new Profile(
                        rs.getString("username"),
                        rs.getString("first_name"),
                        rs.getString("last_name"),
                        rs.getString("job_title"),
                        rs.getString("notes"),
                        rs.getString("email"),
                        roles,
                        rs.getObject("tenant_id", UUID.class));
        return new Row(
                new Account(rs.getObject("id", UUID.class), profile),
                rs.getObject("subject", UUID.class),
                rs.getString("state"),
                rs.getString("pending_profile"));
    }
}
