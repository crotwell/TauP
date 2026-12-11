package edu.sc.seis.TauP.cmdline;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import edu.sc.seis.TauP.*;
import edu.sc.seis.TauP.cmdline.args.OutputTypes;
import edu.sc.seis.TauP.cmdline.args.VelocityModelArgs;
import edu.sc.seis.TauP.gson.GsonUtil;
import edu.sc.seis.seisFile.mseed3.MSeed3Record;
import io.undertow.Undertow;
import io.undertow.server.HttpHandler;
import io.undertow.server.HttpServerExchange;
import io.undertow.server.handlers.BlockingHandler;
import io.undertow.server.handlers.PathHandler;
import io.undertow.server.handlers.ResponseCodeHandler;
import io.undertow.server.handlers.resource.ClassPathResourceManager;
import io.undertow.server.handlers.resource.ResourceHandler;
import io.undertow.util.Headers;
import io.undertow.util.HttpString;
import io.undertow.util.Methods;
import io.undertow.util.MimeMappings;
import org.json.JSONArray;
import org.json.JSONObject;
import picocli.CommandLine;

import java.io.*;
import java.net.http.HttpHeaders;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;

import static edu.sc.seis.TauP.JSONLabels.*;


public class TauP_WebServe extends TauP_Tool {

    /**
     * Default for local usage, no prefix to urls
     *
     */
    public TauP_WebServe() {
        super(null);
        TauModelLoader.enableSafeModel();
    }

    /**
     * Default for local usage, no prefix to urls
     *
     */
    public TauP_WebServe(String wsNamespace) {
        this();
        this.wsNamespace = wsNamespace;
    }

    @Override
    public void init() {

    }

    public void printWelcomeMessage() {
        System.out.println();
        System.out.println("   TauP Web is available at:");
        System.out.println("   http://"+host+":"+port);
        System.out.println("or");
        System.out.println("   http://"+host+":"+port+"/"+wsNamespace+"/"+wsServiceName+"/"+wsServiceVersion);
        System.out.println();
        if (allowCORS) {
            System.out.println("CORS enabled.");
        }
    }

    @Override
    public void start() {

        HttpHandler taupToolHandler = new HttpHandler() {
            @Override
            public void handleRequest(final HttpServerExchange exchange) throws Exception {
                try {
                    handleTauPRequest(exchange);
                } catch (Exception e) {
                    Alert.warning(e);
                    e.printStackTrace(System.err);
                    if(exchange.isResponseChannelAvailable()) {
                        final String errorPage = "<html><head><title>Error</title></head><body>"
                                +"<h3>Internal Error</h3>"
                                +"<p>"+exchange.getRequestURL()+"?"+exchange.getQueryString()+"</p>"
                                +"<p>"+e.getMessage()+"</p>"
                                +"</body></html>";
                        exchange.getResponseHeaders().put(Headers.CONTENT_LENGTH, "" + errorPage.length());
                        exchange.getResponseHeaders().put(Headers.CONTENT_TYPE, "text/html");
                        exchange.setStatusCode(500);
                        exchange.getResponseSender().send(errorPage);
                    }
                    exchange.getResponseSender().send(e.getMessage());
                    throw e;
                }
            }

            public void handleTauPRequest(final HttpServerExchange exchange) throws Exception {
                String path = exchange.getRequestPath();
                Alert.debug("handle TauP: "+path);
                if (path.equals("favicon.ico")) {
                    new ResponseCodeHandler(404).handleRequest(exchange);
                    return;
                }
                while (path.startsWith("/")) {
                    path = path.substring(1); // trim first slash
                }
                String namespace = "";
                String service = DEFAULT_SERVICE;
                String version = DEFAULT_SERVICE_VERSION;
                String toolname = "";
                String cmdLineToolname = "";
                String[] splitPath = path.split("/");

                if (splitPath.length >= 4) {
                    // namespace, service, verson, tool like FDSNWS
                    // uscws/taup/1/time?deg=35&p=PKP
                    namespace = splitPath[0];
                    service = splitPath[1];
                    version = splitPath[2];
                    toolname = splitPath[3];
                    if (Objects.equals(toolname, "query")) {
                        // map query to time for compatibility with FDSN style ws
                        toolname = "time";
                    }
                    if (splitPath.length>=5) {
                        cmdLineToolname = splitPath[4];
                    }
                    Alert.debug("load via split: ns: "+namespace+" ser: "+service+" ver: "+version+" tool: "+toolname);
                } else if (splitPath.length >= 1) {
                    // simple url where tool is whole path
                    namespace = wsNamespace;
                    service = wsServiceName;
                    version = wsServiceVersion;
                    if (isKnownTool(splitPath[0])) {
                        toolname = splitPath[0];
                        if (splitPath.length>=2) {
                            cmdLineToolname = splitPath[1];
                        }
                        Alert.debug("load via single: "+toolname);
                    }
                }
                if (wsNamespace.equals(namespace) && wsServiceName.equals(service)) {
                    if (wsServiceVersion.equals(version)) {
                        if (allowCORS) {
                            exchange.getResponseHeaders().put(new HttpString("Access-Control-Allow-Origin"), "*");
                        }
                        if (toolname.equals(MODEL_NAMES)) {
                            handleKnownModels(exchange);
                        } else if (toolname.equals(CMD_LINE) && ToolRun.isKnownToolName(cmdLineToolname)) {
                            TauP_Tool tool = createTool(cmdLineToolname);
                            handleCmdLine(tool, exchange);
                        } else if (toolname.equals(PARAM_HELP)) {
                            handleParamHelp(exchange);
                        } else if (ToolRun.isKnownToolName(toolname)) {
                            if (ToolRun.isKnownWebToolName(toolname)) {
                                handleTauPTool(exchange, namespace, service, version, toolname);
                            } else {
                                // fail if one of disabled web tools, like create or setsac
                                new ResponseCodeHandler(404).handleRequest(exchange);
                                exchange.getResponseSender().send(createVersionsPage("Tool "+toolname+" not available for web"));
                                return;
                            }
                        }
                        // otherwise, let other handlers give it a try
                    } else {
                        Alert.info("Unknown version: "+version);

                        new ResponseCodeHandler(404).handleRequest(exchange);
                        exchange.getResponseSender().send(createVersionsPage("Tool Version "+version+" unknown"));
                    }
                }
            }

            public boolean isKnownTool(String toolname) {
                if (toolname == null || toolname.isEmpty()) {
                    return false;
                }
                if (toolname.startsWith(CMD_LINE)
                        || toolname.equals(PARAM_HELP)
                        || toolname.equals(MODEL_NAMES)) {
                    return true;
                }
                return ToolRun.isKnownWebToolName(toolname);
            }

            public void handleTauPTool(final HttpServerExchange exchange,
                                       String namespace,
                                       String service,
                                       String version,
                                       String toolname) throws Exception {
                Alert.debug("Try to run as tool: " + toolname);
                TauP_Tool tool = null;
                if ( ToolRun.isKnownWebToolName(toolname)) {
                    tool = createTool(toolname);
                }
                if (tool == null) {
                    Alert.debug("Can't find tool for :"+toolname+" in "+exchange.getRequestPath());
                    new ResponseCodeHandler(404).handleRequest(exchange);
                    exchange.getResponseSender().send(createVersionsPage("Can't find tool for "+toolname));
                    return;
                }
                Alert.debug("Handle via TauP Tool:" + toolname);
                Map<String, Deque<String>> queryParams;
                if (exchange.getRequestMethod().equals(Methods.GET)) {
                    queryParams = exchange.getQueryParameters();
                    webRunTool(tool, queryParams, exchange);
                } else if (exchange.getRequestMethod().equals(Methods.POST)) {
                    BufferedInputStream bufin = new BufferedInputStream(exchange.getInputStream());
                    String contents = new String(bufin.readAllBytes()).trim();
                    JSONObject postParams = new JSONObject(contents);
                    // special values

                    if (postParams.has(QUAKEML_TEXT)) {
                        setQuakeML(tool, postParams.getString(QUAKEML_TEXT));
                        postParams.remove(QUAKEML_TEXT);
                    }
                    if (postParams.has(STAXML_TEXT)) {
                        setStationXML(tool, postParams.getString(STAXML_TEXT));
                        postParams.remove(STAXML_TEXT);
                    }
                    if (postParams.has(VELOCITYMODEL_TEXT)) {
                        VelocityModel vMod = GsonUtil.createGsonBuilder().create().fromJson(postParams.getString(VELOCITYMODEL_TEXT), VelocityModel.class);
                        setNamedDisconModel(tool, vMod);
                        postParams.remove(VELOCITYMODEL_TEXT);
                    }
                    if (postParams.has(VELOCITYMODELMERGE_TEXT)) {
                        VelocityModel vMod = GsonUtil.createGsonBuilder().create().fromJson(postParams.getString(VELOCITYMODELMERGE_TEXT), VelocityModel.class);
                        setMergeNamedDisconModel(tool, vMod);
                        postParams.remove(VELOCITYMODELMERGE_TEXT);
                    }
                    queryParams = createQueryParamsFromPost(postParams, exchange);
                    webRunTool(tool, queryParams, exchange);
                } else {
                    new ResponseCodeHandler(404).handleRequest(exchange);
                    exchange.getResponseSender().send(createVersionsPage("Only GET,POST supported for "
                            +toolname+", but was "+exchange.getRequestMethod()));
                    return;
                }

            }
        };

        ResourceHandler resHandler = new ResourceHandler(
                new ClassPathResourceManager(TauP_Web.class.getClassLoader(),
                        "edu/sc/seis/TauP/html"));
        MimeMappings nmm = MimeMappings.builder(true)
                .addMapping("mjs", "application/javascript")
                .addMapping("tvel", "text/plain")
                .addMapping("nd", "text/plain")
                .build();
        resHandler.setMimeMappings(nmm);
        resHandler.addWelcomeFiles("index.html");
        PathHandler pathHandler = new PathHandler(resHandler);
        String prefix = "/"+wsNamespace+"/"+wsServiceName+"/"+wsServiceVersion;
        HttpHandler toolAndResHandler = new HttpHandler() {
            @Override
            public void handleRequest(HttpServerExchange exchange) throws Exception {
                taupToolHandler.handleRequest(exchange);
                if (exchange.isComplete()) {
                    return;
                }
                if (exchange.getRequestPath().startsWith(prefix)) {
                    exchange.setRequestPath(exchange.getRequestPath().substring(prefix.length()));
                }
                resHandler.handleRequest(exchange);
            }
        };
        HttpHandler serviceVersionList = new HttpHandler() {
            @Override
            public void handleRequest(HttpServerExchange exchange) throws Exception {
                String path = exchange.getRequestPath();
                if (path.startsWith("/")) {
                    path = path.substring(1);
                }
                if (path.endsWith("/")) {
                    path = path.substring(0, path.length()-1);
                }
                String[] splitPath = path.split("/");
                if (splitPath.length > 2 ) {
                    String version = splitPath[2];
                    new ResponseCodeHandler(404).handleRequest(exchange);
                    exchange.getResponseSender().send(createVersionsPage("serviceVersionList Version "+version+" unknown"));
                    return;
                }
                if (path.equals(wsNamespace+"/"+wsServiceName)) {
                    String versionsPage = "<!DOCTYPE html>\n<html><head><title>Service Versions</title></head><body>"
                            + "<h3><a href=\"/"+wsNamespace+"\">"+wsNamespace+"</a>/"+wsServiceName+" Service Versions:</h3>\n";

                    versionsPage += "<a href=\"" + "/" + wsNamespace + "/" + wsServiceName + "/" + wsServiceVersion + "\">"
                            + "/" + wsNamespace + "/" + wsServiceName + "/" + wsServiceVersion + "</a>\n"
                            + "</body></html>";
                    exchange.getResponseSender().send(versionsPage);
                    return;

                } else if (TauPConfig.DEBUG) {
                    Alert.debug("serviceVersionList No handle "+path+"  expect: "+"/"+wsNamespace+"/"+wsServiceName);
                }
            }
        };
        HttpHandler servicesList = new HttpHandler() {
            @Override
            public void handleRequest(HttpServerExchange exchange) throws Exception {
                String path = exchange.getRequestPath();
                if (path.startsWith("/")) {
                    path = path.substring(1);
                }
                if (path.endsWith("/")) {
                    path = path.substring(0, path.length()-1);
                }
                if (path.equals(wsNamespace)) {
                    String servicesPage = "<!DOCTYPE html>\n<html><head><title>Services</title></head><body>"
                            + "<h3>Known "+wsNamespace+" Services:</h3>\n";

                    servicesPage += "<a href=\"" + "/" + wsNamespace + "/" + wsServiceName  + "\">"
                            + "/" + wsNamespace + "/" + wsServiceName  + "</a>\n"
                            + "</body></html>";
                    configContentType(OutputTypes.HTML, exchange);
                    exchange.getResponseSender().send(servicesPage);
                    return;
                } else if (TauPConfig.VERBOSE){
                    Alert.debug("servicesList No handle "+path+"  expect: "+"/"+wsNamespace);
                }
            }
        };
        // add taup tools at ws path like /uscws/taup/3/time?deg=35&p=P
        pathHandler.addPrefixPath(prefix, toolAndResHandler);
        // services
        pathHandler.addPrefixPath("/"+wsNamespace, servicesList);
        // versions
        pathHandler.addPrefixPath("/"+wsNamespace+"/"+wsServiceName, serviceVersionList);
        // also add taup tools at root, like /time?deg=35&p=P
        pathHandler.addPrefixPath("/", toolAndResHandler);
        server = Undertow.builder()
                .addHttpListener(port, host)
                .setHandler(new BlockingHandler(pathHandler)).build();
        server.start();
        printWelcomeMessage();
    }

    public static void setQuakeML(TauP_Tool tool, String quakemlText) {
        if (tool instanceof TauP_AbstractRayTool) {
            ((TauP_AbstractRayTool)tool).getDistanceArgs().setQuakemlText(quakemlText);
        } else if (tool instanceof TauP_DistAz) {
            ((TauP_DistAz)tool).setQuakemlText(quakemlText);
        } else if (tool instanceof TauP_Spikes) {
            ((TauP_Spikes)tool).setQuakemlText(quakemlText);
        } else if (tool instanceof TauP_SetMSeed3) {
            ((TauP_SetMSeed3)tool).setQuakemlText(quakemlText);
        } else {
            throw new IllegalArgumentException("Tool " + tool.getClass().getName() + " doesn't support quakeml");
        }
    }

    public static void setNamedDisconModel(TauP_Tool tool, VelocityModel vMod) throws SlownessModelException, TauModelException, IOException {
        if (tool instanceof TauP_VelocityMerge) {
            ((TauP_VelocityMerge) tool).inputFileArgs.setVelocityModel(vMod);
        } else {
            TauModel tMod = TauModelLoader.createTauModel(vMod);
            if (tool instanceof TauP_AbstractRayTool) {
                ((TauP_AbstractRayTool) tool).modelArgs.setTMod(tMod);
            } else if (tool instanceof TauP_ReflTransPlot) {
                ((TauP_ReflTransPlot) tool).modelArgs.setTMod(tMod);
            } else if (tool instanceof TauP_VelocityPlot) {
                VelocityModelArgs vModArg = new VelocityModelArgs();
                vModArg.setVelocityModel(vMod);
                ((TauP_VelocityPlot) tool).velModelArgs.addIfNotAlready(vModArg);
            } else {
                throw new IllegalArgumentException("Tool " + tool.getClass().getName() + " doesn't support nameddiscon model");
            }
        }
    }

    public static void setMergeNamedDisconModel(TauP_Tool tool, VelocityModel vMod) throws SlownessModelException, TauModelException, IOException {
        if (tool instanceof TauP_VelocityMerge) {
            ((TauP_VelocityMerge) tool).overlayModelArgs.setVelocityModel(vMod);
        } else {
            throw new IllegalArgumentException("Tool " + tool.getClass().getName() + " doesn't support mergenameddiscon model");
        }
    }

    public static void setStationXML(TauP_Tool tool, String stationxmlText) {
        if (tool instanceof TauP_AbstractRayTool) {
            ((TauP_AbstractRayTool)tool).getDistanceArgs().setStationxmlText(stationxmlText);
        } else if (tool instanceof TauP_DistAz) {
            ((TauP_DistAz)tool).setStationxmlText(stationxmlText);
        } else if (tool instanceof TauP_Spikes) {
            ((TauP_Spikes)tool).setStationxmlText(stationxmlText);
        } else if (tool instanceof TauP_SetMSeed3) {
            ((TauP_SetMSeed3)tool).setStationxmlText(stationxmlText);
        } else {
            throw new IllegalArgumentException("Tool " + tool.getClass().getName() + " doesn't support stationxml");
        }
    }

    public static Map<String, Deque<String>> createQueryParamsFromPost(JSONObject postParams, HttpServerExchange exchange) {
        Map<String, Deque<String>> queryParams = new HashMap<String, Deque<String>>();
        for (String key : postParams.keySet()) {
            if (!queryParams.containsKey(key)) {
                queryParams.put(key, new ArrayDeque<>());
            }
            Object val = postParams.get(key);
            if (val instanceof String) {
                queryParams.get(key).add((String) val);
            } else if ( val instanceof Number || val instanceof Boolean) {
                queryParams.get(key).add(val.toString());
            } else if (val instanceof JSONArray) {
                JSONArray a = (JSONArray) val;
                for( Object o : a.toList()) {
                    if (o instanceof String) {
                        queryParams.get(key).add((String) o);
                    } else if (o instanceof Number) {
                        queryParams.get(key).add( o.toString());
                    } else {
                        throw new RuntimeException("POST params has array with non-string: "+key+" "+val);
                    }
                }
            } else {
                throw new RuntimeException("POST params has non-string "+key+" "+val);
            }
        }
        return queryParams;
    }

    @Override
    public void destroy() throws TauPException {
        if (server != null) {
            try {
                server.stop();
            } finally {
                server = null;
            }
        }
    }

    @Override
    public void validateArguments() throws TauModelException {

    }

    public String createVersionsPage(String errorMessage) {
        String versionsPage = "<!DOCTYPE html>\n<html><head><title>Unknown Service Version</title></head><body>";
        if (errorMessage != null ) {
            versionsPage+="<h1>Error: "+errorMessage+"</h1>\n";
        }
        versionsPage+= "<h3><a href=\"/"+wsNamespace+"\">"+wsNamespace+"</a>/"+wsServiceName+" Service Versions:</h3>\n";

        versionsPage += "<a href=\"" + "/" + wsNamespace + "/" + wsServiceName + "/" + wsServiceVersion + "\">"
                + "/" + wsNamespace + "/" + wsServiceName + "/" + wsServiceVersion + "</a>\n"
                + "</body></html>";
        return versionsPage;
    }

    public void configContentType(String format, HttpServerExchange exchange) throws TauPException {
        String contentType;
        switch (format) {
            case OutputTypes.HTML:
                contentType = "text/html";
                break;
            case OutputTypes.TEXT:
            case OutputTypes.GMT:
            case OutputTypes.ND:
            case OutputTypes.LOCSAT:
                contentType = "text/plain";
                break;
            case OutputTypes.CSV:
                contentType = "text/csv";
                break;
            case OutputTypes.SVG:
                contentType = "image/svg+xml";
                break;
            case OutputTypes.JSON:
                contentType = "application/json";
                break;
            case OutputTypes.MS3:
                contentType = "application/x-miniseed3"; // should update to const in seisFile

                break;
            default:
                throw new TauPException("Unknown format: " + format);
        }
        exchange.getResponseHeaders().put(Headers.CONTENT_TYPE, contentType);
    }

    public TauP_Tool createTool(String toolToRun) {
        while (toolToRun.startsWith("/")) {
            toolToRun = toolToRun.substring(1);
        }
        return ToolRun.getToolForName(toolToRun);
    }

    static Pattern allowedModelNamePat = Pattern.compile("[^[\\w._-]]");

    public static List<String> disableOptions = List.of(
            "o", "output", "help", "version",
            "debug", "verbose", "config", "prop", "phasefile",
            "nd", "tvel", "modmerge", "ndmerge", "tvelmerge",
            "staxml", "quakeml"
            // should allow remote access to sid and eid?
            //"sid", "eid"
    );

    public static List<String> queryParamsToCmdLineArgs(CommandLine.Model.CommandSpec spec,
                                                        Map<String, Deque<String>> queryParams) throws TauPException {
        List<String> out = new ArrayList<>();

        for (String qp : queryParams.keySet()) {
            String dashedQP = (qp.length() == 1 ? "-" : "--")+qp;
            if (disableOptions.contains(qp)) {
                // ignore these options
                throw new TauPException("Query param not allowed: "+qp);
            }

            CommandLine.Model.OptionSpec op = spec.findOption(dashedQP);

            Deque<String> qpList = queryParams.get(qp);
            if (qp.equalsIgnoreCase("mod") || qp.equalsIgnoreCase("model")) {
                // since this might become a file lookup, make sure no directory chars, so model name
                // can be only [a-zA-Z0-9._-]
                for (String p : qpList) {
                    if (allowedModelNamePat.matcher(p).find()) {
                        throw new TauPException("Modelname contains unallowed characters: "+p);
                    }
                }
            }
            if (op != null) {
                if (op.typeInfo().isBoolean()) {
                    if (qpList.size() == 1 && qpList.getFirst().equalsIgnoreCase("false")) {
                        // don't add boolean flags if value is false as flag means true
                    } else if (qpList.size() == 1 && qpList.getFirst().equalsIgnoreCase("true")) {
                        // skip value as just a flag
                        out.add(dashedQP);
                    }
                } else {
                    out.add(dashedQP);
                    if (op.splitRegex().trim().isEmpty()) {
                        // default split is whitespace, so split on comma
                        List<String> paramItems = new ArrayList<>();
                        for (String p : qpList) {
                            paramItems.addAll(Arrays.asList(p.split(",")));
                        }
                        if (op.isMultiValue() && op.arity().min()>1 && op.arity().min() == op.arity().max() && paramItems.size() % op.arity().max()==0) {
                            // many of arity, like --station lat lon
                            int idx = 0;
                            for (String p : paramItems) {
                                out.add(p);
                                if (idx <= paramItems.size() - op.arity().max() && idx % op.arity().max() == op.arity().max() - 1) {
                                    out.add(dashedQP);
                                }
                                idx++;
                            }
                        } else if (op.isMultiValue() && op.arity().max()==1) {
                            // multiple, but each item needs a dash arg in front
                            // zap original dashedQP
                            out.remove(out.size()-1);
                            for (String p : paramItems) {
                                out.add(dashedQP);
                                out.add(p);
                            }
                        } else {
                            out.addAll(paramItems);
                        }
                    } else if (op.splitRegex().trim().equals(",")) {
                        String commaList = "";
                        for (String p : qpList) {
                            commaList += p+",";
                        }
                        commaList = commaList.substring(0, commaList.length()-1);
                        out.add(commaList);
                    } else {
                        // add as is and let picocli handle comma splitting
                        out.addAll(queryParams.get(qp));
                    }
                }
                continue;
            } else if (qp.equalsIgnoreCase("format")) {
                if (qpList.size() > 1) {
                    throw new TauPException("Only one format at a time: " + qpList.getFirst() + " " + qpList.peek());
                }

                String format = "--" + qpList.getFirst();
                op = spec.findOption(format);
                if (op != null) {
                    out.add(format);
                    continue;
                }
            }
            for (String unarg : spec.commandLine().getUnmatchedArguments()) {
                Alert.warning(unarg);
            }
            Alert.warning(spec.commandLine().getUsageMessage());
            throw new TauPException("Unknown parameter: '"+qp+"' value: '"+qpList.getFirst()+"'");
        }
        return out;
    }

    public void handleParamHelp(HttpServerExchange exchange) throws TauPException {
        TauP_Tool tool;
        Map<String, Deque<String>> queryParams = exchange.getQueryParameters();
        if (queryParams.containsKey("tool")) {
            String toolname = queryParams.get("tool").getFirst();
            tool = createTool(toolname);
            JsonObject out = new JsonObject();
            out.addProperty("tool", toolname);
            CommandLine cmd = new CommandLine(tool);
            CommandLine.Model.CommandSpec spec = cmd.getCommandSpec();
            if (queryParams.containsKey("param")) {
                String arg = queryParams.get("param").getFirst();
                String dashedQP = (arg.length() == 1 ? "-" : "--")+arg;
                CommandLine.Model.OptionSpec op = spec.findOption(dashedQP);
                if (op != null) {
                    String desc = "";
                    for (String s : op.description()) {
                        desc += s;
                    }
                    out.addProperty("param", arg);
                    out.addProperty(JSONLabels.DESC, desc);
                }
            } else {
                out.addProperty("name", cmd.getCommandName());
                JsonArray allOps = new JsonArray();
                out.add("params", allOps);
                for (CommandLine.Model.OptionSpec op : spec.options()) {
                    JsonObject opObj = new JsonObject();
                    JsonArray nameArr = new JsonArray(op.names().length);
                    for (String n : op.names()) {
                        nameArr.add(n);
                    }
                    opObj.add("name", nameArr);
                    String descStr = "";
                    for (String n : op.description()) {
                        descStr += n+"\n";
                    }
                    opObj.addProperty("desc", descStr.trim());
                    allOps.add(opObj);
                }
            }
            //configContentType(OutputTypes.JSON, exchange);
            Gson gson = GsonUtil.createGsonBuilder().create();
            exchange.getResponseSender().send(gson.toJson(out));
            return;
        }
        throw new TauPException("Unable to create param help for "+exchange.getQueryString()+" "+(queryParams.containsKey("tool")));
    }

    public void handleKnownModels(HttpServerExchange exchange) {
        Gson gson = GsonUtil.createGsonBuilder().create();
        exchange.getResponseSender().send(gson.toJson(getKnownModels()));
    }

    public List<String> getKnownModels() {
        List<String> out = new ArrayList<>();
            out.addAll(StdModelGenerator.standardModels);
        out.addAll(TauModelLoader.otherVelocityModels.keySet());
        return out;
    }

    public void handleCmdLine(TauP_Tool tool, HttpServerExchange exchange) throws TauPException {
        CommandLine cmd = new CommandLine(tool);
        CommandLine.Model.CommandSpec spec = cmd.getCommandSpec();
        java.util.Map<java.lang.String,java.util.Deque<java.lang.String>> queryParams;
        List<String> specialNonCmdLine = new ArrayList<>();
        if (exchange.getRequestMethod().equals(Methods.GET)) {
            queryParams = exchange.getQueryParameters();
        } else if (exchange.getRequestMethod().equals(Methods.POST)) {
            try {
                BufferedInputStream bufin = new BufferedInputStream(exchange.getInputStream());
                String contents = new String(bufin.readAllBytes()).trim();
                JSONObject postParams = new JSONObject(contents);
                // special values
                List<String> disallowParams = List.of(QUAKEML_TEXT, STAXML_TEXT, VELOCITYMODEL_TEXT, VELOCITYMODELMERGE_TEXT);
                for (String disallowedCmd : disallowParams) {
                    if (postParams.has(disallowedCmd)) {
                        specialNonCmdLine.add(disallowedCmd);
                        postParams.remove(disallowedCmd);
                    }
                }
                queryParams = createQueryParamsFromPost(postParams, exchange);
            } catch (IOException e) {
                throw new TauPException("Unable to parse post params", e);
            }
        } else {
            throw new TauPException("Unknown http method: "+exchange.getRequestMethod());
        }

        List<String> argList = queryParamsToCmdLineArgs(spec, queryParams);
        StringBuilder buffer = new StringBuilder();
        buffer.append(TauP_Tool.toolNameFromClass(tool.getClass()));
        for (String s : argList) {
            buffer.append(" " + s);
        }
        if ( !specialNonCmdLine.isEmpty()) {
            buffer.append(" # ");
            for (String c : specialNonCmdLine) {
                buffer.append(c+" ");
            }
            buffer.append("not allowed on command line");
        }
        configContentType(OutputTypes.TEXT, exchange);
        exchange.getResponseSender().send(buffer.toString());
    }

    public void webRunTool(TauP_Tool tool, Map<String, Deque<String>> queryParams, HttpServerExchange exchange) throws Exception {
        StringWriter sw = new StringWriter();
        CommandLine cmd = new CommandLine(tool);
        cmd.setOut(new PrintWriter(sw));
        CommandLine.Model.CommandSpec spec = cmd.getCommandSpec();
        List<String> argList = queryParamsToCmdLineArgs(spec, queryParams);
        ArrayList<String> modList = new ArrayList<>();
        if (queryParams.containsKey("mod")) {
            modList.addAll(queryParams.get("mod"));
        }
        if (queryParams.containsKey("model")) {
            modList.addAll(queryParams.get("model"));
        }
        List<String> knownModels = getKnownModels();
        for (String mod : modList) {
            if ( ! knownModels.contains(mod)) {
                throw new VelocityModelException("Unknown model "+mod+" in "+tool.getClass().getName());
            }
        }
        argList.add("-o");
        argList.add("stdout");
        
        StringBuilder buffer = new StringBuilder();
        buffer.append(TauP_Tool.toolNameFromClass(tool.getClass()));
        for (String s : argList) {
            buffer.append(" "+s);
        }
        Alert.debug("  "+buffer);
        try {
            CommandLine.ParseResult parseResult = cmd.parseArgs(argList.toArray(argList.toArray(new String[0])));
            tool.setOutFileBase("stdout");

            // Did user request usage help (--help)?
            if (cmd.isUsageHelpRequested()) {
                if (queryParams.containsKey("format") && queryParams.get("format").getFirst().equalsIgnoreCase("json")) {
                    ByteArrayOutputStream byteOout = new ByteArrayOutputStream();
                    PrintStream ps = new PrintStream(byteOout);
                    cmd.usage(ps);
                    ps.close();
                    JSONObject out = new JSONObject();
                    out.put("help", new String(byteOout.toByteArray(), StandardCharsets.UTF_8));
                    cmd.getOut().write(out.toString());
                } else {
                    cmd.usage(cmd.getOut());
                }
                // Did user request version help (--version)?
            } else if (cmd.isVersionHelpRequested()) {
                if (queryParams.containsKey("format") && queryParams.get("format").getFirst().equalsIgnoreCase("json")) {
                    TauP_Version versionTool = new TauP_Version();
                    versionTool.printResultJSON(cmd.getOut());
                } else {
                    cmd.printVersionHelp(cmd.getOut());
                }
            } else if (tool instanceof TauP_Spikes) {
                // special because output is not text
                TauP_Spikes taup_spikes = (TauP_Spikes) tool;
                try {
                    taup_spikes.validateArguments();
                } catch (Exception e) {
                    if(exchange.isResponseChannelAvailable()) {
                        exchange.setStatusCode(500);
                        exchange.setReasonPhrase(e.getMessage());
                        exchange.endExchange();
                        return;
                    }
                }
                List<MSeed3Record> allRecords = new ArrayList<>();
                //List<MSeed3Record> wkbjRecords = wkbj.calcWKBJ(wkbj.getDistances());
                //allRecords.addAll(wkbjRecords);
                List<MSeed3Record> spikeRecords = taup_spikes.calcSpikes(taup_spikes.getRayCalculatables());
                allRecords.addAll(spikeRecords);

                List<ByteBuffer> bufList = new ArrayList<>();
                for (MSeed3Record ms3 : allRecords) {
                    bufList.add(ms3.asByteBuffer());
                }
                exchange.getResponseSender().send(bufList.toArray(new ByteBuffer[0])); //.send(ByteBuffer.wrap(buf.array()));
            } else {
                // invoke the business logic
                Integer statusCode = tool.call();
                cmd.setExecutionResult(statusCode);
                if (statusCode != 0) {
                    Alert.warning("\nWARN: status code non-zero: "+statusCode+"\n");
                }

                configContentType(tool.getOutputFormat(), exchange);
                exchange.getResponseSender().send(sw.toString());

            }

        } catch (CommandLine.ParameterException e) {
            // bad parameter of some type:

            Alert.warning("\nBad Param in tool exec: "+TauP_Tool.toolNameFromClass(tool.getClass())+" "+e.getMessage()+"\n");
            if(exchange.isResponseChannelAvailable()) {
                exchange.setStatusCode(500);
                exchange.setReasonPhrase(e.getMessage());
                if (queryParams.containsKey("format")) {
                    String content = "";
                    if (queryParams.get("format").getFirst().equalsIgnoreCase("json")) {
                        JSONObject errObj = new JSONObject();
                        errObj.put("type", "error");
                        errObj.put("message", e.getMessage());
                        content = errObj.toString(2);
                        exchange.getResponseSender().send(content);
                    } else {
                        // use default html content?
                    }
                }
                exchange.endExchange();
                return;
            } else {
                throw e;
            }
        } catch (Exception e) {
            Alert.warning("\nException in tool exec: "+e.getMessage()+"\n");
            Alert.warning("  "+buffer);
            Alert.warning("  "+e);
            throw e;
        }
    }

    @Override
    public String getOutputFormat() {
        return null;
    }

    Undertow server;

    // see edu.sc.seis.TauP.TauP_Web for picocli cmd line interface
    public int port = 7409;

    public String host = "localhost";

    public String wsNamespace = DEFAULT_SERVICE_NAMESPACE;
    public String wsServiceName = DEFAULT_SERVICE;
    public String wsServiceVersion = DEFAULT_SERVICE_VERSION;

    boolean allowCORS = true;

    public static final String PARAM_HELP = "paramhelp";
    public static final String CMD_LINE = "cmdline";
    public static final String MODEL_NAMES = "modelnames";

    public static final String DEFAULT_SERVICE_NAMESPACE = "localws";
    public static final String DEFAULT_SERVICE = "taup";
    public static final String DEFAULT_SERVICE_VERSION = "3";

}
