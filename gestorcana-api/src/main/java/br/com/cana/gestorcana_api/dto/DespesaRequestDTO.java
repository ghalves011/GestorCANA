package br.com.cana.gestorcana_api.dto;

import br.com.cana.gestorcana_api.entity.TipoDespesa;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import jakarta.validation.constraints.*;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Entrada do POST e do PUT de /despesas (RNF16: validação campo a campo).
 * As regras que dependem de mais de um campo (descrição obrigatória para OUTROS)
 * e a data não futura (fuso de São Paulo) ficam no DespesaService.
 */
public record DespesaRequestDTO(

        // RN05
        @NotBlank(message = "Informe o nome da despesa.")
        @Size(max = 100, message = "O nome pode ter no máximo 100 caracteres.")
        String nome,

        // RN05: opcional, mas obrigatória para OUTROS (validado no service)
        @Size(max = 500, message = "A descrição pode ter no máximo 500 caracteres.")
        String descricao,

        // RN05 / RN07 (a data futura é recusada no service)
        @NotNull(message = "Informe a data da despesa.")
        LocalDate data,

        // RN05 / RN08
        @NotNull(message = "Informe o tipo da despesa.")
        TipoDespesa tipo,

        // RN06: inteiro >= 1 (1.5 não vira 1: ver QuantidadeInteira)
        @NotNull(message = "Informe a quantidade.")
        @Min(value = 1, message = "A quantidade deve ser no mínimo 1.")
        @JsonDeserialize(using = DespesaRequestDTO.QuantidadeInteira.class)
        Integer quantidade,

        // RN06 / RNF11: maior que zero, até 2 casas decimais, cabe em NUMERIC(10,2)
        @NotNull(message = "Informe o valor unitário.")
        @DecimalMin(value = "0.00", inclusive = false, message = "O valor unitário deve ser maior que R$ 0,00.")
        @Digits(integer = 8, fraction = 2,
                message = "O valor unitário deve ter no máximo 2 casas decimais (e até R$ 99.999.999,99).")
        BigDecimal valorUnitario
) {

    /**
     * Por padrão o Jackson aceita 1.5 num campo inteiro e grava 1, em silêncio.
     * Aqui só passa número inteiro de verdade; o resto vira 400 no campo "quantidade".
     */
    public static class QuantidadeInteira extends StdDeserializer<Integer> {

        public QuantidadeInteira() {
            super(Integer.class);
        }

        @Override
        public Integer deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            // Só aceita inteiro que caiba em int (2.147.483.647); decimal, texto ou número enorme → 400
            if (p.currentToken() != JsonToken.VALUE_NUMBER_INT || p.getNumberType() != JsonParser.NumberType.INT) {
                throw InvalidFormatException.from(p, "A quantidade deve ser um número inteiro.", p.getText(),
                        Integer.class);
            }
            return p.getIntValue();
        }
    }
}
