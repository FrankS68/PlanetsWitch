package de.witchcafe.feedback;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Where "Das ist doof" sends the wishes: address of Vikunja, project and API token. One row for the
 * whole app, entered by an admin. The token is only in the database (H2 below data/auth), it is
 * never shown again and in no {@code toString()}.
 */
@Entity
@Table(name = "vikunja_settings")
public class VikunjaSettings {

    static final long ID = 1L;

    @Id
    private Long id = ID;

    @Column(name = "base_url", length = 500)
    private String baseUrl = "";

    @Column(name = "project_id")
    private Long projectId;

    @Column(name = "api_token", length = 500)
    private String apiToken;

    public VikunjaSettings() {}

    public String getBaseUrl() { return baseUrl == null ? "" : baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl == null ? "" : baseUrl.strip(); }
    public Long getProjectId() { return projectId; }
    public void setProjectId(Long projectId) { this.projectId = projectId; }
    public boolean hasApiToken() { return apiToken != null && !apiToken.isBlank(); }
    void setApiToken(String apiToken) { this.apiToken = apiToken; }

    /** only for the calls to Vikunja, never for the user interface */
    VikunjaClient.Target target() {
        return new VikunjaClient.Target(getBaseUrl(), projectId == null ? 0 : projectId, apiToken);
    }

    public boolean isComplete() {
        return !getBaseUrl().isBlank() && projectId != null && projectId > 0 && hasApiToken();
    }

    @Override
    public String toString() {
        return "VikunjaSettings[" + getBaseUrl() + ", Projekt " + projectId + ", Token "
                + (hasApiToken() ? "gespeichert" : "fehlt") + "]";
    }
}
