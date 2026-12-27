package com.project.EventAPI.dto.request;

import java.math.BigDecimal;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record ItemEventoRequestDTO(
    @NotBlank(message = "A descrição é obrigatória") @Size(max = 120, message = "A descrição deve ter no máximo 120 caracteres") String descricao,
    @Digits(integer = 36, fraction = 2, message = "Use até 36 dígitos inteiros e 2 casas decimais")
    @PositiveOrZero(message = "O valor não pode ser negativo") BigDecimal valor) {
}
