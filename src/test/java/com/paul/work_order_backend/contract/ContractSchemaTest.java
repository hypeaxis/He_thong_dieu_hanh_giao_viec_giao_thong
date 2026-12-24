package com.paul.work_order_backend.contract;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

/** The response check itself: a wrong body must be refused with the place of the problem. */
class ContractSchemaTest {

    private static final JsonNode CONTRACT = YAMLMapper.builder().build().readTree(Path.of("contracts/openapi.yaml").toFile());

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", value = {
            "ReturnReceipt  | {'ticketId':1,'version':3,'status':'WAITING_CD'}                      | -",
            "ReturnReceipt  | {'ticketId':1,'version':3}                                            | $.status is missing",
            "ReturnReceipt  | {'ticketId':1,'version':3,'status':'WAITING_CD','title':'x'}          | $.title is not in the contract",
            "ReturnReceipt  | {'ticketId':'1','version':3,'status':'WAITING_CD'}                    | $.ticketId is not an integer",
            "ReturnReceipt  | {'ticketId':1,'version':0,'status':'WAITING_CD'}                      | $.version 0 is below the minimum",
            "ReturnReceipt  | {'ticketId':1,'version':3,'status':'CLOSED'}                          | $.status \"CLOSED\" is not in [\"WAITING_CD\"]",
            "ReturnReceipt  | {'ticketId':null,'version':3,'status':'WAITING_CD'}                   | $.ticketId is null",
            "ApproveRequest | {'expectedVersion':1,'decision':'ok'}                                 | -",
            "ApproveRequest | {'expectedVersion':1,'decision':'not_ok','reason':'x','ftUserId':2}   | -",
            "ApproveRequest | {'expectedVersion':1,'decision':'ok','reason':'x','ftUserId':2}       | $ matches 0 oneOf options instead of 1",
            "UploadRequest  | {'expectedVersion':1,'files':[]}                                      | $.files has 0 items",
            "AssignRequest  | {'expectedVersion':1,'ftUserId':2,'dueAt':'tomorrow'}                 | $.dueAt is not a date-time"
    })
    void acceptsTheContractAndNamesWhatBreaksIt(String schema, String json, String problem) {
        JsonNode body = JsonMapper.builder().build().readTree(json.replace('\'', '"'));
        assertThat(ContractSchema.problems(CONTRACT, CONTRACT.path("components").path("schemas").path(schema), body))
                .isEqualTo(problem == null ? java.util.List.of() : java.util.List.of(problem));
    }
}
