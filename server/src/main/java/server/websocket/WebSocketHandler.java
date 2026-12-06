package server.websocket;
import chess.ChessGame;
import chess.ChessMove;
import chess.InvalidMoveException;
import com.google.gson.Gson;
import dataaccess.AuthDAO;
import dataaccess.DataAccessException;
import dataaccess.GameDAO;
import io.javalin.websocket.*;
import model.AuthData;
import model.GameData;
import websocket.commands.*;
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
                case MAKE_MOVE -> {
                    MakeMoveCommand moveCommand = new Gson().fromJson(ctx.message(), MakeMoveCommand.class);
                    makeMove(connection, auth.username(), game, moveCommand.getChessMove());
                }
                case LEAVE -> leave(connection, auth.username(), game);
                case RESIGN -> resign(auth.username(), game);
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

    private void makeMove(Connection connection, String username, GameData game, ChessMove move)
            throws InvalidMoveException, DataAccessException, IOException {
        if (move == null) {
            throw new IllegalArgumentException("no move provided");
        }
        ChessGame chess = game.game();
        ChessGame.TeamColor userColor = null;
        if (username.equals(game.whiteUsername())) {
            userColor = ChessGame.TeamColor.WHITE;
        } else if (username.equals(game.blackUsername())) {
            userColor = ChessGame.TeamColor.BLACK;
        }
        if (userColor == null) {
            throw new IllegalArgumentException("observers cannot make moves");
        }
        if (chess.isGameOver()) {
            throw new IllegalArgumentException("game is over");
        }
        if (userColor != chess.getTeamTurn()) {
            throw new IllegalArgumentException("not your turn");
        }

        chess.makeMove(move);
        ChessGame.TeamColor next = chess.getTeamTurn();
        String nextPlayer = (next == ChessGame.TeamColor.WHITE) ? game.whiteUsername() : game.blackUsername();
        String msg = null;
        if (chess.isInCheckmate(next)) {
            chess.setGameOver(true);
            msg = nextPlayer + " is in checkmate";
        } else if (chess.isInStalemate(next)) {
            chess.setGameOver(true);
            msg = nextPlayer + " is in stalemate";
        } else if (chess.isInCheck(next)) {
            msg = nextPlayer + " is in check";
        }
        gameDAO.updateGame(game);

        connections.broadcast(game.gameID(), null, new LoadGameMessage(chess));
        connections.broadcast(game.gameID(), connection, new NotificationMessage(username + " moved " + move));
        if (msg != null) {
            connections.broadcast(game.gameID(), null, new NotificationMessage(msg));
        }
    }

    private void leave(Connection connection, String username, GameData game) throws DataAccessException, IOException {
        if (username.equals(game.whiteUsername())) {
            gameDAO.updateGame(new GameData(game.gameID(), null, game.blackUsername(), game.gameName(), game.game()));
        } else if (username.equals(game.blackUsername())) {
            gameDAO.updateGame(new GameData(game.gameID(), game.whiteUsername(), null, game.gameName(), game.game()));
        }
        connections.remove(game.gameID(), connection);
        connections.broadcast(game.gameID(), null, new NotificationMessage(username + " left the game"));
    }

    private void resign(String username, GameData game) throws IOException, DataAccessException {
        if (!(username.equals(game.whiteUsername()) || username.equals(game.blackUsername()))) {
            throw new IllegalArgumentException("observers cannot resign");
        }
        if (game.game().isGameOver()) {
            throw new IllegalArgumentException("game is already over");
        }

        game.game().setGameOver(true);
        gameDAO.updateGame(game);
        connections.broadcast(game.gameID(), null,  new NotificationMessage(username + " resigned"));
    }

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
