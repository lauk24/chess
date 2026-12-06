package websocket.messages;

public class NotificationMessage extends ServerMessage {
    private final String notificationMessage;

    public NotificationMessage (String notificationMessage) {
        super(ServerMessageType.LOAD_GAME);
        this.notificationMessage = notificationMessage;
    }

    public String getNotificationMessage() {
        return notificationMessage;
    }
}