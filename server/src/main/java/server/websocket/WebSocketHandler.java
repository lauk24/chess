package server.websocket;
import com.google.gson.Gson;
import dataaccess.AuthDAO;
import dataaccess.GameDAO;
import io.javalin.websocket.*;
import websocket.commands.UserGameCommand;


public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler {
    private final ConnectionManager connections;
    private final GameDAO gameDAO;
    private final AuthDAO authDAO;

    public WebSocketHandler(ConnectionManager connections, GameDAO gameDAO, AuthDAO authDAO)  {
        this.connections = connections;
        this.gameDAO = gameDAO;
        this.authDAO = authDAO;
    }

    @Override
    public void handleConnect(WsConnectContext ctx) {
        System.out.println("Websocket Connected");
        ctx.enableAutomaticPings();
    }

    @Override
    public void handleMessage(WsMessageContext ctx) {
        UserGameCommand command = new Gson().fromJson(ctx.message(), UserGameCommand.class);
        var connection = new SessionConnection(ctx.session);
        switch (command.getCommandType()) {
            case CONNECT -> ;
            case MAKE_MOVE -> ;
            case LEAVE -> ;
            case RESIGN -> ;
        }
    }

    @Override
    public void handleClose(WsCloseContext ctx) {
        System.out.println("Websocket closed");
    }

    private void leave(Connection connection) {

    }
}
