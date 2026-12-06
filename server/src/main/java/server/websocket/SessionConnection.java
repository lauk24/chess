package server.websocket;

import org.eclipse.jetty.websocket.api.Session;

import java.io.IOException;
import java.util.Objects;

public record SessionConnection(Session session) implements Connection {
    @Override
    public boolean isOpen() {
        return session.isOpen();
    }
    @Override
    public void send(String message) throws IOException {
        synchronized (session) {
            session.getRemote().sendString(message);
        }
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        SessionConnection that = (SessionConnection) o;
        return Objects.equals(session, that.session);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(session);
    }
}
