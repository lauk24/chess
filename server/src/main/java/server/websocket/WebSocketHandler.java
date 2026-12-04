package server.websocket;
import com.google.gson.Gson;
import dataaccess.AuthDAO;
import dataaccess.GameDAO;
import io.javalin.websocket.*;
import model.AuthData;
import model.GameData;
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
        var connection = new SessionConnection(ctx.session);
        try {
            UserGameCommand command = new Gson().fromJson(ctx.message(), UserGameCommand.class);
            AuthData auth = authDAO.getAuth(command.getAuthToken());
            if (auth == null) {
                throw new IllegalArgumentException("unauthorized");
            }
            GameData game = gameDAO.getGame(command.getGameID());
            if (game == null){
                throw new IllegalArgumentException("game not found");
            }
            switch (command.getCommandType()) {
                case CONNECT -> connect(connection, auth.username(), game);
                case MAKE_MOVE -> makeMove();
                case LEAVE -> leave();
                case RESIGN -> sendError();
            }
        } catch (Exception ex) {

        }
    }

    private void connect(Connection connection, String username, GameData game) {
        connections.add(game.gameID(), connection);
    }

    private void makeMove() {}

    private void leave() {}

    private void sendError() {}

    @Override
    public void handleClose(WsCloseContext ctx) {
        System.out.println("Websocket closed");
    }

    private void leave(Connection connection) {

    }
}
