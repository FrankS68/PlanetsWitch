package de.witchcafe.feedback;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/**
 * A wish sent with "Das ist doof": who, when, from which page, the text and, once it is there, its
 * task in Vikunja. Whether it is done is only known in Vikunja.
 */
@Entity
@Table(name = "wish", indexes = @Index(name = "idx_wish_user", columnList = "user_id"))
public class Wish {

    static final int TEXT_LENGTH = 5000;
    private static final int PAGE_LENGTH = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private Long id;

    /** e.g. planets:hawkeye418 */
    @Column(name = "user_id", nullable = false, length = 200)
    private String userId;

    @Column(name = "user_name", length = 200)
    private String userName;

    @Column(name = "wish_text", nullable = false, length = TEXT_LENGTH)
    private String text;

    @Column(name = "page", length = PAGE_LENGTH)
    private String page;

    /** null as long as the wish has not reached Vikunja */
    @Column(name = "task_id")
    private Long taskId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Wish() {}

    public Wish(String text, WishService.Context context, Instant createdAt) {
        this.userId = context.userId();
        this.userName = context.user();
        this.text = text;
        this.page = context.page().length() <= PAGE_LENGTH ? context.page() : context.page().substring(0, PAGE_LENGTH);
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public String getUserId() { return userId; }
    public String getUserName() { return userName; }
    public String getText() { return text; }
    public String getPage() { return page; }
    public Long getTaskId() { return taskId; }
    void setTaskId(Long taskId) { this.taskId = taskId; }
    public Instant getCreatedAt() { return createdAt; }
}
