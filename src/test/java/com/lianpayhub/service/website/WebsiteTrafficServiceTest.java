package com.lianpayhub.service.website;

import java.time.*;
import java.sql.ResultSet;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static com.lianpayhub.service.website.WebsiteTrafficService.Period.*;

class WebsiteTrafficServiceTest {
    @Test void shanghaiMidnightAndMonthBoundary() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(anyString(),eq(Long.class))).thenReturn(0L);
        var service = new WebsiteTrafficService(jdbc);
        var now = LocalDateTime.of(2027,1,1,0,12);
        assertEquals("hour:2027010100:",WebsiteTrafficService.hourKey(Instant.parse("2026-12-31T16:00:00Z")));
        doAnswer(call -> {
            RowCallbackHandler handler = call.getArgument(1);
            ResultSet rs = mock(ResultSet.class);
            when(rs.getString(1)).thenReturn("hour:2026123101:PRODUCT:2","hour:2026123123:PRODUCT:2",
                    "hour:2026123123:PRODUCT:1","hour:2027010100:ACTION:1:abc");
            when(rs.getLong(2)).thenReturn(2L,4L,5L,3L);
            for(int n=0;n<4;n++) handler.processRow(rs);
            return null;
        }).when(jdbc).query(anyString(),any(RowCallbackHandler.class),eq("hour:2026122600:"),eq("hour:2027010101:"));
        var week = service.reportAt(WEEK,now);
        assertEquals(7,week.points().size());
        assertEquals(11,week.points().get(5).views());
        assertEquals(3,week.points().getLast().clicks());
        assertEquals("PRODUCT:2",week.rankings().get("PRODUCT").getFirst().target());
        assertEquals(6,week.rankings().get("PRODUCT").getFirst().hits());
        assertEquals(1,service.reportAt(TODAY,now).points().size());
        assertEquals(24,service.reportAt(YESTERDAY,now).points().size());
        verify(jdbc).query(anyString(),any(RowCallbackHandler.class),eq("hour:2026123100:"),eq("hour:2027010100:"));
    }
}
