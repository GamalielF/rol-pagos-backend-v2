package ec.fin.coopsanjose.rol_pagos_backend_final.notificacion.correo;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** El correo nombra al dueño del rol a partir de lo que guarda el AD: apellidos primero y en mayúsculas. */
class PlantillaAvisoTitularTest {

    private static Map<String, String> variables(PlantillaAviso.Titular titular) {
        return PlantillaAviso.variables(YearMonth.of(2026, 11), "http://localhost:4200", "fsepa@coopsanjose.fin.ec",
                7L, LocalDate.of(2026, 11, 25), titular);
    }

    @Test
    void saludaPorElNombreYMuestraElNombreCompletoEnOrdenNatural() {
        Map<String, String> v = variables(new PlantillaAviso.Titular("SEPA MORA FABIO GAMALIEL",
                "ANALISTA DE TECNOLOGIA", " FSEPA "));

        assertThat(v).containsEntry("FirstName", "Fabio")
                .containsEntry("NombreCompleto", "Fabio Gamaliel Sepa Mora")
                .containsEntry("Cargo", "Analista de Tecnologia")
                .containsEntry("Usuario", "fsepa")
                .containsEntry("FechaPublicacion", "miércoles, 25 de noviembre de 2026");
    }

    @Test
    void losApellidosCompuestosNoConfundenElNombre() {
        assertThat(PlantillaAviso.primerNombre("DE LA TORRE PEREZ JUAN CARLOS")).isEqualTo("Juan");
        assertThat(PlantillaAviso.nombreLegible("DE LA TORRE PEREZ JUAN CARLOS")).isEqualTo("Juan Carlos de la Torre Perez");
        assertThat(PlantillaAviso.primerNombre("MUÑOZ DEL SALTO MARÍA JOSÉ")).isEqualTo("María");
    }

    @Test
    void conPocasPalabrasNoInventaUnOrden() {
        assertThat(PlantillaAviso.primerNombre("PEREZ JUAN")).isEqualTo("Juan");
        assertThat(PlantillaAviso.nombreLegible("PEREZ LOPEZ JUAN")).isEqualTo("Perez Lopez Juan");
    }

    @Test
    void sinDatosDelTitularElSaludoQuedaGenericoYNadaEsNulo() {
        Map<String, String> v = variables(PlantillaAviso.Titular.DESCONOCIDO);

        assertThat(v.values()).doesNotContainNull();
        assertThat(v).containsEntry("FirstName", "Colaborador/a").containsEntry("NombreCompleto", "")
                .containsEntry("Cargo", "").containsEntry("Usuario", "");
        assertThat(variables(null)).containsEntry("FirstName", "Colaborador/a");
    }

    @Test
    void noLlevaDatosDelRolDePago() {
        assertThat(variables(new PlantillaAviso.Titular("SEPA MORA FABIO GAMALIEL", null, "fsepa")).keySet())
                .noneMatch(k -> k.toLowerCase().contains("cedula") || k.toLowerCase().contains("total")
                        || k.toLowerCase().contains("sueldo"));
    }
}
