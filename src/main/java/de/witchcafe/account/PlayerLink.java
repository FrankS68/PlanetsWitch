package de.witchcafe.account;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Says which planets.nu account belongs to a login of another provider (Discord). Several logins may
 * belong to the same account. Logins with a planets.nu account need no link, see {@link OwnPlayerService}.
 */
@Entity
@Table(name = "player_link")
public class PlayerLink {

    /** how the link was proven */
    public enum Proof { PROFILE_CODE, ADMIN }

    /** the login, e.g. discord:1234 */
    @Id
    @Column(name = "user_id", nullable = false, length = 200)
    private String userId;

    /** the planets.nu account; unlike the name it stays when the account is renamed */
    @Column(name = "account_id", nullable = false)
    private long accountId;

    /** spelled as at planets.nu */
    @Column(name = "player_name", nullable = false, length = 200)
    private String playerName;

    /** not an enum column: H2 would refuse values added later */
    @Column(name = "proof", nullable = false, length = 20)
    private String proof;

    @Column(name = "linked_at", nullable = false)
    private Instant linkedAt;

    protected PlayerLink() {
    }

    PlayerLink(String userId, PlanetsProfile profile, Proof proof, Instant linkedAt) {
        this.userId = userId;
        this.accountId = profile.accountId();
        this.playerName = profile.name();
        this.proof = proof.name();
        this.linkedAt = linkedAt;
    }

    public String getUserId() { return userId; }
    public long getAccountId() { return accountId; }
    public String getPlayerName() { return playerName; }
    public Proof getProof() { return Proof.valueOf(proof); }
    public Instant getLinkedAt() { return linkedAt; }
}
