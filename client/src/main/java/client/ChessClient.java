package client;
import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPiece;
import chess.ChessPosition;
import client.websocket.ServerMessageObserver;
import model.GameData;
import ui.BoardPrinter;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import static ui.EscapeSequences.*;

import java.util.*;

public class ChessClient implements ServerMessageObserver {
    private enum State {
        SIGNED_OUT,
        SIGNED_IN,
        PLAYING
    }

    private final ServerFacade server;
    private State state = State.SIGNED_OUT;
    private final Scanner scanner = new Scanner(System.in);
    private List<GameData> games = new ArrayList<>();
    private volatile ChessGame currentGame;
    private int currentGameID;
    private volatile boolean whiteBottom = true;

    public ChessClient(int port) {
        server = new ServerFacade(port, this);
    }

    public void run() {
        System.out.println("Welcome to chess! Type help to view commands");

        var result = "";
        while (!result.equals("quit")) {
            printPrompt();
            String line = scanner.nextLine();
            try {
                result = eval(line);
                System.out.print(SET_TEXT_COLOR_BLUE + result);
            } catch (Throwable e){
                var msg = e.getMessage();
                System.out.print(msg);
            }
        }
        System.out.println();
    }

    private void printPrompt() {
        System.out.print("\n" + RESET_TEXT_COLOR + ">>> " + SET_TEXT_COLOR_GREEN);
    }

    private String eval(String input) {
        try {
            String[] tokens = input.trim().split("\\s+");
            String cmd = (tokens.length > 0) ? tokens[0].toLowerCase() : "help";
            String[] params = Arrays.copyOfRange(tokens, 1, tokens.length);
            if (state == State.SIGNED_OUT) {
                return switch(cmd) {
                    case "register" -> register(params);
                    case "login" -> login(params);
                    case "quit" -> "quit";
                    default -> help();
                };
            }
            if (state == State.PLAYING) {
                return switch(cmd) {
                    case "redraw" -> redraw();
                    case "move" -> move(params);
                    case "highlight" -> highlight(params);
                    case "resign" -> resign();
                    case "leave" -> leave();
                    default -> help();
                };
            }
            return switch(cmd) {
                case "logout" -> logout();
                case "create" -> createGame(params);
                case "list" -> listGames();
                case "play" -> joinGame(params);
                case "observe" -> observeGame(params);
                default -> help();
            };
        } catch (ResponseException ex) {
            return ex.getMessage();
        }
    }

    private String register(String... params) throws ResponseException{
        if (params.length == 3) {
            server.register(params[0], params[1], params[2]);
            state = State.SIGNED_IN;
            return "Registered and logged in as " + params[0] + ".";
        }
        throw new ResponseException(ResponseException.Code.ClientError,
                "Expected: register <USERNAME> <PASSWORD> <EMAIL>");
    }
    private String login(String... params) throws ResponseException{
        if (params.length == 2) {
            server.login(params[0], params[1]);
            state = State.SIGNED_IN;
            return "Logged in as " + params[0] + ".";
        }
        throw new ResponseException(ResponseException.Code.ClientError,
                "Expected: login <USERNAME> <PASSWORD>");
    }

    private String logout() throws ResponseException{
        server.logout();
        state = State.SIGNED_OUT;
        games = new ArrayList<>();
        return "Logged out.";
    }

    private String createGame(String ... params) throws ResponseException{
        if (params.length >= 1) {
            String gameName = String.join(" ", params);
            int gameID = server.createGame(gameName);
            games = server.listGames();
            for (int i = 0; i < games.size(); i++) {
                if (games.get(i).gameID() == gameID) {
                    return "Created game " + gameName + " (" + (i+1) + ").";
                }
            }
            return "Created game " + gameName + ".";
        }
        throw new ResponseException(ResponseException.Code.ClientError,
                "Expected: create <NAME>");
    }

    private String listGames() throws ResponseException {
        games = server.listGames();
        if (games.isEmpty()) {
            return "There are no current games. Use create <NAME> to start one.";
        }
        var result = new StringBuilder();
        for (int i = 0; i < games.size(); i++) {
            var game = games.get(i);
            result.append(String.format("%d. %s (white: %s, black: %s)%n",
                    i + 1,
                    game.gameName(),
                    game.whiteUsername() == null ? "-" : game.whiteUsername(),
                    game.blackUsername() == null ? "-" : game.blackUsername()));
        }
        return result.toString();
    }

    private GameData getGameFromString(String numberString) throws ResponseException {
        int number;
        try {
            number = Integer.parseInt(numberString);
        } catch (NumberFormatException ex) {
            throw new ResponseException(ResponseException.Code.ClientError,
                    "The game number must be a positive integer.");
        }
        games = server.listGames();
        if (number >= 1 && number <= games.size()) {
            return games.get(number - 1);
        }
        throw new ResponseException(ResponseException.Code.ClientError,
                "Game " +  number + " does not exist. Use list to see all current games.");
    }

    private String joinGame(String... params) throws ResponseException {
        if (params.length == 2) {
            var game = getGameFromString(params[0]);
            ChessGame.TeamColor color;
            switch (params[1].toLowerCase()) {
                case "white" -> color = ChessGame.TeamColor.WHITE;
                case "black" -> color = ChessGame.TeamColor.BLACK;
                default -> throw new ResponseException(ResponseException.Code.ClientError,
                        "The color must be white or black.");
            }
            server.joinGame(game.gameID(), color);
            currentGameID = game.gameID();
            whiteBottom = (color == ChessGame.TeamColor.WHITE);
            server.connect(currentGameID);
            state = State.PLAYING;
            return "Joined " + game.gameName() + " as " + color + ".";
        }
        throw new ResponseException(ResponseException.Code.ClientError,
                "Expected: play <NUMBER> <WHITE|BLACK>");
    }

    private String observeGame(String... params) throws ResponseException {
        if (params.length == 1) {
            var game = getGameFromString(params[0]);
            currentGameID = game.gameID();
            whiteBottom = true;
            server.connect(currentGameID);
            state = State.PLAYING;
            return "Observing " + game.gameName() + ".";
        }
        throw new ResponseException(ResponseException.Code.ClientError,
                "Expected observe <NUMBER>");
    }

    private String redraw() throws ResponseException {
        if (currentGame == null) {
            throw new ResponseException(ResponseException.Code.ClientError,
                    "The game has not loaded yet.");
        }
        return BoardPrinter.draw(currentGame.getBoard(), whiteBottom);
    }

    private String move (String... params) throws ResponseException {
        if (params.length < 2 || params.length > 3) {
            throw new ResponseException(ResponseException.Code.ClientError,
                    "Expected: move <FROM> <TO> [QUEEN|ROOK|BISHOP|KNIGHT]");
        }
        ChessPosition from = parsePosition(params[0]);
        ChessPosition to = parsePosition(params[1]);
        ChessPiece.PieceType promotion = null;
        if (params.length == 3) {
            promotion = switch(params[2].toLowerCase()) {
                case "queen" -> ChessPiece.PieceType.QUEEN;
                case "rook" -> ChessPiece.PieceType.ROOK;
                case "bishop" -> ChessPiece.PieceType.BISHOP;
                case "knight" -> ChessPiece.PieceType.KNIGHT;
                default -> throw new ResponseException(ResponseException.Code.ClientError,
                        "Promotion must be queen, rook, bishop, or knight.");
            };
        }
        server.makeMove(currentGameID, new ChessMove(from, to, promotion));
        return "";
    }

    private String highlight(String... params) throws ResponseException {
        if (currentGame == null) {
            throw new ResponseException(ResponseException.Code.ClientError,
                    "The game has not loaded yet.");
        }
        if (params.length != 1) {
            throw new ResponseException(ResponseException.Code.ClientError,
                    "Expected: highlight <SQUARE>");
        }
        ChessPosition position = parsePosition(params[0]);
        Set<ChessPosition> squares = new HashSet<>();
        squares.add(position);
        Collection<ChessMove> moves = currentGame.validMoves(position);
        if (moves != null) {
            for (ChessMove move : moves) {
                squares.add(move.getEndPosition());
            }
        }
        return BoardPrinter.draw(currentGame.getBoard(), whiteBottom, squares);
    }

    private String resign() throws ResponseException {
        System.out.print("Are you sure you want to resign? (yes/no): ");
        if (scanner.nextLine().trim().equalsIgnoreCase("yes")) {
            server.resign(currentGameID);
        }
        return "";
    }
    private String leave() throws ResponseException {
        server.leave(currentGameID);
        state = State.SIGNED_IN;
        currentGame = null;
        return "You left the game.";
    }

    private ChessPosition parsePosition(String posText) throws ResponseException {
        posText = posText.toLowerCase();
        if (posText.length() != 2
                || posText.charAt(0) < 'a' || posText.charAt(0) > 'h'
                || posText.charAt(1) < '1' || posText.charAt(1) > '8') {
            throw new ResponseException(ResponseException.Code.ClientError,
                    "Squares look like e2.");
        }
        return new ChessPosition(posText.charAt(1) - '0', posText.charAt(0) - 'a' + 1);
    }

    private String help() {
        if (state == State.SIGNED_OUT) {
            return """
                    register <USERNAME> <PASSWORD> <EMAIL> - Create an account
                    login <USERNAME> <PASSWORD> - Login into account
                    quit - Exit program
                    help - List commands
                    """;
        }
        if (state == State.PLAYING) {
            return """
                    redraw - Redraw the board
                    move <FROM> <TO> [PROMOTION] - Make a move
                    highlight <SQUARE> - Show all legal moves for a piece
                    resign - Forfeit the game
                    leave - Leave the game
                    help - List commands
                    """;
        }
        return """
                create <NAME> - Create a game
                list - List all games
                play <NUMBER> <WHITE|BLACK> - Join a game
                observe <NUMBER> - Watch a game
                logout - Sign out
                help - List commands
                """;
    }

    @Override
    public void notify(ServerMessage message) {
        switch (message.getServerMessageType()) {
            case LOAD_GAME -> {
                currentGame = ((LoadGameMessage) message).getGame();
                System.out.println();
                System.out.print(BoardPrinter.draw(currentGame.getBoard(), whiteBottom));
                System.out.print("\n" + currentGame.getTeamTurn() + " to move");
            }
            case NOTIFICATION -> System.out.print("\n" + ((NotificationMessage) message).getNotificationMessage());
            case ERROR -> System.out.print("\n" + ((ErrorMessage) message).getErrorMessage());
        }
        printPrompt();
    }

}
