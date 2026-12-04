package server;

import com.google.gson.Gson;
import dataaccess.*;
import dataaccess.sql.SqlAuthDAO;
import dataaccess.sql.SqlGameDAO;
import dataaccess.sql.SqlUserDAO;
import io.javalin.*;
import io.javalin.http.Context;
import server.websocket.ConnectionManager;
import server.websocket.WebSocketHandler;
import service.*;

import java.util.Map;

public class Server {

    private final Javalin javalin;
    private final ClearService clearService;
    private final UserService userService;
    private final GameService gameService;
    private final WebSocketHandler webSocketHandler;

    public Server() {
        AuthDAO authDAO;
        GameDAO gameDAO;
        UserDAO userDAO;
        try {
            userDAO = new SqlUserDAO();
            gameDAO = new SqlGameDAO();
            authDAO = new SqlAuthDAO();
        } catch (DataAccessException ex) {
            throw new RuntimeException(ex.getMessage());
        }

        clearService = new ClearService(authDAO, gameDAO, userDAO);
        userService = new UserService(authDAO, userDAO);
        gameService = new GameService(authDAO, gameDAO);
        webSocketHandler = new WebSocketHandler(new ConnectionManager(), gameDAO, authDAO);

        ClearHandler clearHandler = new ClearHandler(clearService);
        UserHandler userHandler = new UserHandler(userService);
        GameHandler gameHandler = new GameHandler(gameService);


        javalin = Javalin.create(config -> config.staticFiles.add("web"))
                .delete("/db", clearHandler)
                .post("/user", userHandler::register)
                .post("/session", userHandler::login)
                .delete("/session", userHandler::logout)
                .post("/game", gameHandler::createGame)
                .get("/game", gameHandler::listGames)
                .put("/game", gameHandler::joinGame)
                .exception(BadRequestException.class, this::badRequestHandler)
                .exception(AlreadyTakenException.class, this::alreadyTakenHandler)
                .exception(UnauthorizedException.class, this::unauthorizedHandler)
                .exception(Exception.class, this::exceptionHandler)
                .ws("/ws", ws -> {
                    ws.onConnect(webSocketHandler);
                    ws.onMessage(webSocketHandler);
                    ws.onClose(webSocketHandler);
                });
    }

    private void badRequestHandler(Exception ex, Context ctx) {
        sendError(ctx, 400, ex.getMessage());
    }

    private void alreadyTakenHandler(Exception ex, Context ctx) {
        sendError(ctx, 403, ex.getMessage());
    }

    private void unauthorizedHandler(Exception ex, Context ctx) {
        sendError(ctx, 401, ex.getMessage());
    }

    private void exceptionHandler(Exception ex, Context ctx) {
        sendError(ctx, 500, ex.getMessage());
    }

    private void sendError(Context ctx, int errorCode, String message) {
        ctx.status(errorCode);
        ctx.result(new Gson().toJson(Map.of("message", message)));
    }

    public int run(int desiredPort) {
        javalin.start(desiredPort);
        return javalin.port();
    }

    public void stop() {
        javalin.stop();
    }
}
