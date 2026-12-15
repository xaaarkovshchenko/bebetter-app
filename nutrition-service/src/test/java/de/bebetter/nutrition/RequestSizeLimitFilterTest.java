package de.bebetter.nutrition;

import de.bebetter.nutrition.web.RequestSizeLimitFilter;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.util.unit.DataSize;

import static org.junit.jupiter.api.Assertions.*;

/** Zu große Anfragen werden abgelehnt, bevor sie eingelesen werden. */
class RequestSizeLimitFilterTest {

    private final RequestSizeLimitFilter filter = new RequestSizeLimitFilter(DataSize.ofBytes(10));

    @Test
    void rejectsTooLargeContentLength() throws Exception {
        var request = new MockHttpServletRequest("POST", "/nutrition/log");
        request.setContent(new byte[11]);
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        assertEquals(413, response.getStatus());
        assertNull(chain.getRequest(), "request must not reach the application");
    }

    @Test
    void stopsReadingChunkedBodiesOverTheLimit() throws Exception {
        var request = new MockHttpServletRequest("POST", "/nutrition/log") {
            @Override public long getContentLengthLong() { return -1; }
            @Override public int getContentLength() { return -1; }
        };
        request.setContent(new byte[11]);
        var chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        var in = chain.getRequest().getInputStream();
        assertThrows(IOException.class, () -> in.readAllBytes());
    }

    @Test
    void letsSmallRequestsThrough() throws Exception {
        var request = new MockHttpServletRequest("POST", "/nutrition/log");
        request.setContent(new byte[10]);
        var chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        assertEquals(10, chain.getRequest().getInputStream().readAllBytes().length);
    }
}
