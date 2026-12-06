package client.websocket;

import websocket.messages.NotificationMessage;

public interface ServerMessageObserver {
    void notify(NotificationMessage notification);
}

