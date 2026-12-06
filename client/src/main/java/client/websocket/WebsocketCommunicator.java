package client.websocket;

import client.ResponseException;
import com.google.gson.Gson;
import jakarta.websocket.*;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;

public class WebsocketCommunicator extends Endpoint {

    private final Session session;
    private final ServerMessageObserver observer;

    public WebsocketCommunicator(String url, ServerMessageObserver observer) throws ResponseException {
        try {
            url = url.replace("http", "ws");
            URI socketURI = new URI(url + "/ws");
            this.observer = observer;

            WebSocketContainer container = ContainerProvider.getWebSocketContainer();
            this.session = container.connectToServer(this, socketURI);

            this.session.addMessageHandler(String.class, json -> {
                observer.notify(parse(json));
            });
        } catch (URISyntaxException | IOException | DeploymentException ex) {
            throw new ResponseException(ResponseException.Code.ServerError, ex.getMessage());
        }
    }

    private ServerMessage parse(String json) {
        ServerMessage.ServerMessageType type = new Gson().fromJson(json, ServerMessage.class).getServerMessageType();
        return switch (type) {
            case LOAD_GAME -> new Gson().fromJson(json, LoadGameMessage.class);
            case NOTIFICATION -> new Gson().fromJson(json, NotificationMessage.class);
            case ERROR -> new Gson().fromJson(json, ErrorMessage.class);
        };
    }

    @Override
    public void onOpen(Session session, EndpointConfig endpointConfig) {}

    public void send(UserGameCommand command) throws ResponseException {
        try {
            session.getBasicRemote().sendText(new Gson().toJson(command));
        } catch (IOException ex) {
            throw new ResponseException(ResponseException.Code.ServerError, ex.getMessage());
        }
    }

    public void close() throws IOException {
        session.close();
    }
}
