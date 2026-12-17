package com.wifiauditor.core

import com.wifiauditor.core.audit.AuditEngine
import com.wifiauditor.core.audit.AuditInput
import com.wifiauditor.core.audit.ConnectionSnapshot
import com.wifiauditor.core.audit.ReportFormatter
import com.wifiauditor.core.audit.ReportMeta
import com.wifiauditor.core.security.CapabilitiesParser
import com.wifiauditor.core.security.WifiBand
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportFormatterTest {
    @Test fun markdownContainsScoreAndFindings() {
        val result = AuditEngine.run(
            AuditInput(
                connection = ConnectionSnapshot(
                    "Casa", "aa:bb:cc:dd:ee:ff", CapabilitiesParser.parse("[WEP][ESS]"), WifiBand.BAND_2_4,
                    -60, "192.168.0.2", 24, "192.168.0.1", emptyList(), null,
                )
            )
        )
        val md = ReportFormatter.markdown(result, ReportMeta("2026-01-01 10:00", "Casa", "WEP", "192.168.0.1", "192.168.0.2", 3, 5, "1.0"))
        assertTrue(md.contains("Pontuação de segurança: ${result.score}/100"))
        assertTrue(md.contains("WEP obsoleto"))
        assertTrue(md.contains("Recomendação"))
    }
}
