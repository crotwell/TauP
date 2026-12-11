package edu.sc.seis.TauP.cmdline;

import edu.sc.seis.TauP.Alert;
import edu.sc.seis.TauP.TauModelNotFoundException;
import edu.sc.seis.TauP.TauPConfig;
import edu.sc.seis.TauP.TauPConfiguration;
import edu.sc.seis.TauP.cmdline.args.VersionProvider;
import io.github.wasabithumb.jtoml.value.table.TomlTable;
import picocli.AutoComplete;
import picocli.CommandLine;
import org.apache.log4j.BasicConfigurator;

import java.io.*;
import java.util.List;
import java.util.Properties;


@CommandLine.Command(name = "taup",
		description="The TauP Toolkit",
		mixinStandardHelpOptions = true,
		separator = " ",
		defaultValueProvider = TauPConfiguration.class,
		versionProvider= VersionProvider.class,
		subcommands = {
				TauP_Create.class,
				TauP_Curve.class,
				TauP_Config.class,
				TauP_Beachball.class,
				TauP_DistAz.class,
				TauP_VelocityDison.class,
				TauP_Find.class,
				TauP_Walk.class,
				TauP_Path.class,
				TauP_PhaseDescribe.class,
				TauP_Pierce.class,
				TauP_ReflTransPlot.class,
				TauP_SetMSeed3.class,
				TauP_SetSac.class,
				TauP_Spikes.class,
				TauP_Table.class,
				TauP_Time.class,
				TauP_VelocityMerge.class,
				TauP_VelocityPlot.class,
				TauP_Wavefront.class,
				TauP_Web.class,
				AutoComplete.GenerateCompletion.class,
				TauP_Version.class,
				CommandLine.HelpCommand.class
		},
		usageHelpAutoWidth = true)
public class ToolRun {

	public static final String PHASE = "phase";
	public static final String FIND = "find";
	public static final String TIME = "time";
	public static final String PIERCE = "pierce";
	public static final String PATH = "path";
	public static final String BEACHBALL = "beachball";
	public static final String CURVE = "curve";
	public static final String CREATE = "create";
	public static final String CONFIG = "config";
	public static final String SETSAC = "setsac";
	public static final String SETMSEED3 = "setms3";
	public static final String TABLE = "table";
    public static final String VPLOT = "velplot";
	public static final String DISCON = "discon";
	public static final String VELMERGE = "velmerge";
	public static final String WAVEFRONT = "wavefront";
	public static final String SPIKES = "spikes";
	public static final String REFLTRANSPLOT = "refltrans";
	public static final String DISTAZ = "distaz";
	public static final String VERSION = "version";
	public static final String WALK = "walk";

	public static void saveUsageToFile(String toolname, File dir, String filename) throws IOException {
		TauP_Tool tool = getToolForName(toolname);
		if (tool == null) {
			return;
		}
		if ( ! dir.isDirectory()) {dir.mkdirs(); }
		PrintStream fileOut = new PrintStream(new BufferedOutputStream(new FileOutputStream(new File(dir, filename))));
		CommandLine.usage(tool, fileOut);
		fileOut.flush();
		fileOut.close();
	}


    public static boolean dashEquals(String argName, String arg) {
        return arg.equalsIgnoreCase("-"+argName) || arg.equalsIgnoreCase("--"+argName);
    }


	public static CommandLine.Help.ColorScheme colorScheme = new CommandLine.Help.ColorScheme.Builder()
			.commands    (CommandLine.Help.Ansi.Style.bold, CommandLine.Help.Ansi.Style.underline)    // combine multiple styles
			.options     (CommandLine.Help.Ansi.Style.fg_black, CommandLine.Help.Ansi.Style.bold)
			.parameters  (CommandLine.Help.Ansi.Style.fg_black)
			.optionParams(CommandLine.Help.Ansi.Style.italic)
			.errors      (CommandLine.Help.Ansi.Style.fg_red, CommandLine.Help.Ansi.Style.bold)
			.stackTraces (CommandLine.Help.Ansi.Style.italic).build();

	public static boolean isKnownToolName(String toolToRun) {
		switch (toolToRun) {
			case CREATE:
			case CONFIG:
			case BEACHBALL:
			case CURVE:
			case PATH:
			case PHASE:
			case FIND:
			case DISTAZ:
			case PIERCE:
			case SETSAC:
			case SETMSEED3:
			case TABLE:
			case TIME:
			case VPLOT:
			case DISCON:
			case VELMERGE:
			case WAVEFRONT:
			case REFLTRANSPLOT:
			case SPIKES:
			case WALK:
			case VERSION:
				return true;
			default:
				return false;
		}
	}

	public static boolean isKnownWebToolName(String toolToRun) {
		switch (toolToRun) {
			case BEACHBALL:
			case CURVE:
			case PATH:
			case PHASE:
			case FIND:
			case DISTAZ:
			case PIERCE:
			case TIME:
			case VPLOT:
			case DISCON:
			case VELMERGE:
			case WAVEFRONT:
			case REFLTRANSPLOT:
			case SPIKES:
			case VERSION:
				return true;
			case TABLE:
			case CREATE:
			case CONFIG:
			case SETSAC:
			case SETMSEED3:
			case WALK:
			default:
				return false;
		}
	}
	public static TauP_Tool getToolForName(String toolToRun) {
		TauP_Tool tool = null;
		if (toolToRun.contentEquals(CREATE)) {
			tool = new TauP_Create();
		} else if (toolToRun.contentEquals(CONFIG)) {
			tool = new TauP_Config();
		} else if (toolToRun.contentEquals(CURVE)) {
			tool = new TauP_Curve();
		} else if (toolToRun.contentEquals(BEACHBALL)) {
			tool = new TauP_Beachball();
		} else if (toolToRun.contentEquals(PATH)) {
			tool = new TauP_Path();
		} else if (toolToRun.contentEquals(PHASE)) {
			tool = new TauP_PhaseDescribe();
		} else if (toolToRun.contentEquals(FIND)) {
			tool = new TauP_Find();
		} else if (toolToRun.contentEquals(WALK)) {
			tool = new TauP_Walk();
		} else if (toolToRun.contentEquals(DISTAZ)) {
			tool = new TauP_DistAz();
		} else if (toolToRun.contentEquals(PIERCE)) {
			tool = new TauP_Pierce();
		} else if (toolToRun.contentEquals(SETSAC)) {
			tool = new TauP_SetSac();
		} else if (toolToRun.contentEquals(SETMSEED3)) {
			tool = new TauP_SetMSeed3();
		} else if (toolToRun.contentEquals(TABLE)) {
			tool = new TauP_Table();
		} else if (toolToRun.contentEquals(TIME)) {
			tool = new TauP_Time();
		} else if (toolToRun.contentEquals(VPLOT)) {
			tool = new TauP_VelocityPlot();
		} else if (toolToRun.contentEquals(DISCON)) {
			tool = new TauP_VelocityDison();
		} else if (toolToRun.contentEquals(VELMERGE)) {
			tool = new TauP_VelocityMerge();
		} else if (toolToRun.contentEquals(WAVEFRONT)) {
			tool = new TauP_Wavefront();
		} else if (toolToRun.contentEquals(REFLTRANSPLOT)) {
			tool = new TauP_ReflTransPlot();
		} else if (toolToRun.contentEquals(SPIKES)) {
			tool = new TauP_Spikes();
		} else if (toolToRun.contentEquals(VERSION)) {
			tool = new TauP_Version();
		}
		return tool;
	}

	@CommandLine.Option(names = {"-V", "--version"}, versionHelp = true, description = "display version info")
	boolean versionInfoRequested;

	@CommandLine.Option(names = {"--help"}, usageHelp = true, description = "display this help message")
	boolean usageHelpRequested;

	public static void configLogging() {
		BasicConfigurator.configure();
		org.apache.log4j.Logger.getRootLogger().setLevel(org.apache.log4j.Level.WARN);
	}

	public static CommandLine setupCommandForArgs(String[] args) {

		if (args.length>0 && ToolRun.isKnownToolName(args[0])) {
			TauPConfiguration.setTool(args[0]);
		}

		FirstPass firstPass = new FirstPass();
		CommandLine firstPassCmd = new CommandLine(firstPass);
		firstPassCmd.parseArgs(args); // first pass sets values in static TauPConfiguration

		configLogging();
		// precheck args for debug and verbose to aid in debugging picocli issues
		for (String arg : args) {
			if (dashEquals("verbose", arg)) {
				TauPConfig.VERBOSE = true;
			} else if (dashEquals("debug", arg)) {
				TauPConfig.VERBOSE = true;
				TauPConfig.DEBUG = true;
			}
		}
		ToolRun toolRun = new edu.sc.seis.TauP.cmdline.ToolRun();
		CommandLine commandLine = new CommandLine(toolRun);
		commandLine.setPosixClusteredShortOptionsAllowed(false);

		commandLine.setParameterExceptionHandler(new CommandLine.IParameterExceptionHandler() {

			@Override
			public int handleParseException(CommandLine.ParameterException ex, String[] strings) {
				CommandLine cmd = ex.getCommandLine();
				PrintWriter writer = cmd.getErr();
				if (TauPConfig.DEBUG) {
					writer.println(commandLine.getColorScheme().stackTraceText(ex));
				}
				writer.println(commandLine.getColorScheme().errorText(ex.getMessage())); // bold red
				CommandLine.UnmatchedArgumentException.printSuggestions(ex, writer);
				writer.println("Use --help to see all command line options.");

				return cmd.getExitCodeExceptionMapper() != null
						? cmd.getExitCodeExceptionMapper().getExitCode(ex)
						: cmd.getCommandSpec().exitCodeOnInvalidInput();
			}
		});
		CommandLine.IExecutionExceptionHandler errorHandler = new CommandLine.IExecutionExceptionHandler() {
			public int handleExecutionException(Exception ex,
												CommandLine commandLine,
												CommandLine.ParseResult parseResult) {
				if (ex instanceof TauModelNotFoundException) {
					commandLine.getErr().println("\n" + ex.getMessage());
				} else {
					if (TauPConfig.DEBUG) {
						ex.printStackTrace(); // no stack trace
					}
					commandLine.getErr().println(ex.getClass().getName() + " " + ex.getMessage()
							+ "\nUse --debug to get stack trace,"
							+ "\nOr --help to get usage."
					);
					//commandLine.usage(commandLine.getErr());
				}
				return commandLine.getCommandSpec().exitCodeOnExecutionException();
			}
		};
		commandLine.setExecutionExceptionHandler(errorHandler);
		return commandLine;
	}

	public static int mainWithExitCode(String[] args) {
		CommandLine commandLine = setupCommandForArgs(args);
		int result = commandLine.execute(args);

		if (result != 0) {
			commandLine.getErr().println(commandLine.getColorScheme().errorText("Error code: " + result));
		}
		return result;
	}
	public static void main(String... args) {
		boolean doSysExit = true;
		for (String arg : args) {
			if (arg.equals("web")) {
				// need taup web to stay alive after calling start
				doSysExit = false;
				break;
			}
		}
		try {

			int result = mainWithExitCode(args);
			if (doSysExit) {
				System.exit(result);
			}
		} catch(Exception e) {
			Alert.warning("Error starting tool: "+args[0]+" "+e);
			e.printStackTrace();
			System.exit(1001);
		}
	}


	@CommandLine.Command(mixinStandardHelpOptions = true)
	static class FirstPass {

		public TauPConfiguration getTauPConfig() throws IOException {
			if (toolProps == null) {
				toolProps = TauPConfiguration.loadDefaults();
			}
			return toolProps;
		}
		TauPConfiguration toolProps;

		@CommandLine.Option(names = "--prop", description = "load defaults from properties file")
		public void setToolPropsFilename(String filename) throws IOException {
			File f = new File(filename);
			if (! f.exists()) {
				throw new FileNotFoundException(filename); // ToDo better error msg
			}
			TomlTable configToml = getTauPConfig().getConfig();
			Reader r = new BufferedReader(new FileReader(f));
			Properties userProps = new Properties();
			userProps.load(r);
			TauPConfiguration.merge(userProps, configToml);
		}

		@CommandLine.Option(names = "--config", description = "load defaults from toml file")
		public void setToolTomlFilename(String filename) throws IOException {
			File f = new File(filename);
			if (! f.exists()) {
				throw new FileNotFoundException(filename); // ToDo better error msg
			}
			TomlTable configToml = getTauPConfig().getConfig();
			TomlTable userToml = TauPConfiguration.loadCmdToml(f.toPath());
			TauPConfiguration.merge(userToml, configToml);
		}
		
		@CommandLine.Option(names = {"--help"}, usageHelp = true, description = "display this help message")
		boolean usageHelpRequested;

		@CommandLine.Unmatched
		List<String> remainder;
	}

}
