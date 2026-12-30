package de.witchcafe.account;

import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An admin allowed this login to have AI analyses created, see {@link AiGrantService}. */
@Entity
// the name from when it was only about post mortems, kept because the servers have this table
@Table(name = "postmortem_grant")
public class AiGrant {

    /** the login, e.g. discord:1234 or planets:lomize */
    @Id
    @Column(name = "user_id", nullable = false, length = 200)
    private String userId;

    @Column(name = "granted_at", nullable = false)
    private Instant grantedAt;

    /** the day of the last request, null before the first one */
    @Column(name = "last_request_day")
    private LocalDate lastRequestDay;

    protected AiGrant() {
    }

    AiGrant(String userId, Instant grantedAt) {
        this.userId = userId;
        this.grantedAt = grantedAt;
    }

    public String getUserId() { return userId; }
    public Instant getGrantedAt() { return grantedAt; }
    public LocalDate getLastRequestDay() { return lastRequestDay; }
    void setLastRequestDay(LocalDate lastRequestDay) { this.lastRequestDay = lastRequestDay; }
}
