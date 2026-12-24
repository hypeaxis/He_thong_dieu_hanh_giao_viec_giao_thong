package com.paul.work_order_backend.dto.schedule;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.paul.work_order_backend.entity.Priority;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.List;

/**
 * L03 body. A class with setters instead of a record: a setter runs only when the key is present,
 * so an explicit null (forbidden) can be told from an omitted field (unchanged).
 * Limits other than expectedVersion are checked by ScheduleService after 404 and 409.
 */
// isActive() below would otherwise be read as a second, undocumented property "active"
@JsonAutoDetect(isGetterVisibility = JsonAutoDetect.Visibility.NONE)
@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public class PatchScheduleRequest {

    @JsonProperty
    @NotNull(message = "Cần nhập expectedVersion.")
    @Min(value = 1, message = "expectedVersion phải lớn hơn hoặc bằng 1.")
    private Long expectedVersion;

    @JsonProperty
    @Schema(minLength = 1, maxLength = 200)
    private String title;

    @JsonProperty
    private Priority priority;

    @JsonProperty
    @Schema(minimum = "1")
    private Long ftUserId;

    @JsonProperty
    @Schema(minimum = "1", maximum = "525600")
    private Integer durationMinutes;

    @JsonProperty
    @Schema(minLength = 1, maxLength = 120)
    private String cronExpr;

    @JsonProperty
    private Boolean isActive;

    private final List<String> explicitNulls = new ArrayList<>();

    public Long expectedVersion() {
        return expectedVersion;
    }

    public String title() {
        return title;
    }

    public Priority priority() {
        return priority;
    }

    public Long ftUserId() {
        return ftUserId;
    }

    public Integer durationMinutes() {
        return durationMinutes;
    }

    public String cronExpr() {
        return cronExpr;
    }

    public Boolean isActive() {
        return isActive;
    }

    /** Names of the changeable fields the client sent as null. */
    public List<String> explicitNulls() {
        return List.copyOf(explicitNulls);
    }

    @JsonProperty("expectedVersion")
    void setExpectedVersion(Long value) {
        this.expectedVersion = value;
    }

    @JsonProperty("title")
    void setTitle(String value) {
        this.title = track("title", value);
    }

    @JsonProperty("priority")
    void setPriority(Priority value) {
        this.priority = track("priority", value);
    }

    @JsonProperty("ftUserId")
    void setFtUserId(Long value) {
        this.ftUserId = track("ftUserId", value);
    }

    @JsonProperty("durationMinutes")
    void setDurationMinutes(Integer value) {
        this.durationMinutes = track("durationMinutes", value);
    }

    @JsonProperty("cronExpr")
    void setCronExpr(String value) {
        this.cronExpr = track("cronExpr", value);
    }

    @JsonProperty("isActive")
    void setIsActive(Boolean value) {
        this.isActive = track("isActive", value);
    }

    private <T> T track(String field, T value) {
        if (value == null) {
            explicitNulls.add(field);
        }
        return value;
    }
}
