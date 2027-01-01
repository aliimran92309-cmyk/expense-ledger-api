package demo.ledger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:tests")
@AutoConfigureMockMvc
@Transactional
class LedgerTest {
    @Autowired MockMvc api;

    ResultActions submit(String body) throws Exception {
        return api.perform(post("/expenses").contentType("application/json").content(body));
    }

    @Test
    void groupsNormalizedCategoriesAndOrdersByDate() throws Exception {
        submit("""
            {"category":" Food ","amount":0.10,"spentOn":"2025-01-02"}
            """).andExpect(status().isCreated()).andExpect(jsonPath("$.id").isNumber());
        submit("""
            {"category":"food","amount":0.20,"spentOn":"2025-01-01"}
            """).andExpect(status().isCreated());
        submit("""
            {"category":"Bus","amount":2,"spentOn":"2024-12-31"}
            """).andExpect(status().isCreated());
        api.perform(get("/expenses")).andExpect(status().isOk())
            .andExpect(jsonPath("$[0].spentOn").value("2025-01-02"))
            .andExpect(jsonPath("$.length()").value(3));
        api.perform(get("/expenses/summary")).andExpect(status().isOk())
            .andExpect(content().json("""
                [{"category":"bus","total":2},{"category":"food","total":0.30}]
                """, org.springframework.test.json.JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1.001", "10000000000", "null"})
    void rejectsInvalidAmounts(String amount) throws Exception {
        submit("""
            {"category":"bus","amount":%s,"spentOn":"2025-01-01"}
            """.formatted(amount)).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields[0]").value("amount"));
        api.perform(get("/expenses")).andExpect(content().string("[]"));
    }

    @Test
    void reportsAllMissingFields() throws Exception {
        submit("{}").andExpect(status().isBadRequest()).andExpect(content().json("""
            {"code":"INVALID_FIELDS","fields":["amount","category","spentOn"]}
            """, org.springframework.test.json.JsonCompareMode.STRICT));
    }

    @Test
    void rejectsBrokenJson() throws Exception {
        submit("{").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("INVALID_BODY"));
    }
}
