package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint status reason. */
public enum StatusReason {
    @JsonProperty("configured_offline") CONFIGURED_OFFLINE,
    @JsonProperty("door_open") DOOR_OPEN,
    @JsonProperty("error") ERROR,
    @JsonProperty("no_toner") NO_TONER,
    @JsonProperty("not_accepting_jobs") NOT_ACCEPTING_JOBS,
    @JsonProperty("offline") OFFLINE,
    @JsonProperty("out_of_memory") OUT_OF_MEMORY,
    @JsonProperty("output_bin_full") OUTPUT_BIN_FULL,
    @JsonProperty("page_punt") PAGE_PUNT,
    @JsonProperty("paper_jam") PAPER_JAM,
    @JsonProperty("paper_out") PAPER_OUT,
    @JsonProperty("paper_problem") PAPER_PROBLEM,
    @JsonProperty("paused") PAUSED,
    @JsonProperty("pending_deletion") PENDING_DELETION,
    @JsonProperty("server_unknown") SERVER_UNKNOWN,
    @JsonProperty("stopped") STOPPED,
    @JsonProperty("unavailable") UNAVAILABLE,
    @JsonProperty("user_intervention") USER_INTERVENTION,
    @JsonProperty("work_offline") WORK_OFFLINE
}
