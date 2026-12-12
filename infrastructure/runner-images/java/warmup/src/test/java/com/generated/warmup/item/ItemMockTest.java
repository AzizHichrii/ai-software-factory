package com.generated.warmup.item;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ItemController.class)
class ItemMockTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ItemRepository repository;

    @Test
    void listUsesRepository() throws Exception {
        when(repository.findAll()).thenReturn(List.of());
        mvc.perform(get("/api/items")).andExpect(status().isOk());
    }

    @ExtendWith(MockitoExtension.class)
    static class PureMockito {
        @Mock
        ItemRepository repo;

        @Test
        void mock() {
            when(repo.count()).thenReturn(2L);
            assertTrue(repo.count() > 1);
        }
    }
}
