package com.project.EventAPI.dto;

import static org.assertj.core.api.Assertions.assertThat;
import com.project.EventAPI.dto.request.FornecedorRequestDTO;
import com.project.EventAPI.dto.request.ItemEventoRequestDTO;
import com.project.EventAPI.dto.update.FornecedorUpdateDTO;
import com.project.EventAPI.dto.update.ItemEventoUpdateDTO;
import jakarta.validation.Validation;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class MoneyValidationTest {

  @Test
  void deveRespeitarPrecisaoMonetariaDoBanco() {
    try (var factory = Validation.buildDefaultValidatorFactory()) {
      var validator = factory.getValidator();
      var valor = new BigDecimal("1.999");
      for (Object dto : List.of(new ItemEventoRequestDTO("Som", valor), new ItemEventoUpdateDTO(null, valor),
          new FornecedorRequestDTO("Som", null, valor), new FornecedorUpdateDTO(null, null, valor))) {
        assertThat(validator.validate(dto)).hasSize(1);
      }
      assertThat(validator.validate(new ItemEventoRequestDTO("Som", new BigDecimal("1.99")))).isEmpty();
    }
  }
}
