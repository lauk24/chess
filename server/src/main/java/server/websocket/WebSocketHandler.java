package server.websocket;
import com.google.gson.Gson;
import dataaccess.AuthDAO;
import dataaccess.DataAccessException;
import dataaccess.GameDAO;
import io.javalin.websocket.*;
import model.AuthData;
import model.GameData;
import websocket.commands.UserGameCommand;
import websocket.messages.*;
import java.io.IOException;
import java.util.Objects;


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
                case LEAVE -> leave(connection, auth.username(), game);
                case RESIGN -> resign();
            }
        } catch (Exception ex) {
            sendError(connection, "Error: " + ex.getMessage());
        }
    }

    private void connect(Connection connection, String username, GameData game) throws IOException {
        connections.add(game.gameID(), connection);
        connections.sendTo(connection, new LoadGameMessage(game.game()));
        String msg;
        if (username.equals(game.whiteUsername())) {
            msg = username + " joined as white player";
        } else if (username.equals(game.blackUsername())) {
            msg = username + " joined as black player";
        } else {
            msg = username + " joined as observer";
        }
        connections.broadcast(game.gameID(), connection, new NotificationMessage(msg));
    }

    private void makeMove() {}

    private void leave(Connection connection, String username, GameData game) throws DataAccessException, IOException {
        if (username.equals(game.whiteUsername())) {
            gameDAO.updateGame(new GameData(game.gameID(), null, game.blackUsername(), game.gameName(), game.game()));
        } else if (username.equals(game.blackUsername())) {
            gameDAO.updateGame(new GameData(game.gameID(), game.whiteUsername(), null, game.gameName(), game.game()));
        }
        connections.remove(game.gameID(), connection);
        connections.broadcast(game.gameID(), null, new NotificationMessage(username + " left the game"));
    }

    private void resign() {}

    private void sendError(Connection connection, String errorMsg) {
        try {
            connections.sendTo(connection, new ErrorMessage(errorMsg));
        } catch (IOException ex) {

        }
    }

    @Override
    public void handleClose(WsCloseContext ctx) {
        System.out.println("Websocket closed");
    }
}
