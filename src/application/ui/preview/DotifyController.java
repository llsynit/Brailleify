package application.ui.preview;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.LinkedHashMap;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.logging.Logger;
import java.util.stream.Collectors;

import org.daisy.dotify.studio.api.Converter;
import org.daisy.streamline.api.media.AnnotatedFile;
import org.daisy.streamline.api.media.BaseFolder;
import org.daisy.streamline.api.media.FileDetails;
import org.daisy.streamline.api.media.FileSet;
import org.daisy.streamline.api.media.FileSetMaker;
import org.daisy.streamline.api.option.UserOption;
import org.daisy.streamline.api.option.UserOptionValue;
import org.daisy.streamline.api.tasks.CompiledTaskSystem;
import org.daisy.streamline.api.tasks.InternalTask;
import org.daisy.streamline.api.tasks.TaskSystem;
import org.daisy.streamline.api.tasks.TaskSystemException;
import org.daisy.streamline.api.tasks.TaskSystemFactoryException;
import org.daisy.streamline.api.tasks.TaskSystemFactoryMaker;
import org.daisy.streamline.engine.PathTools;
import org.daisy.streamline.engine.RunnerResult;
import org.daisy.streamline.engine.RunnerResults;
import org.daisy.streamline.engine.TaskRunner;

import application.common.BuildInfo;
import application.common.FeatureSwitch;
import application.common.Singleton;
import application.common.SupportedLocales;
import application.l10n.Messages;
import application.pipeline.PipelineEngine;
import application.pipeline.PipelineEngine.Route;
import application.ui.template.TemplateView;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;

/**
 * Provides a controller for Dotify.
 * @author Joel Håkansson
 *
 */
public class DotifyController extends BorderPane implements Converter {
	private static final Logger logger = Logger.getLogger(DotifyController.class.getCanonicalName());
	private static final String PRODUCT_LOCALE_KEY = "product-locale";
	// The first line of the DAISY Pipeline converter's report
	private static final Pattern PRODUCED_BY = Pattern.compile("Produced by (DAISY Pipeline .+)");
	// The converter's message when it saved a PDF ("PDF (ASCII braille): /path/book.pdf")
	private static final Pattern PDF_SAVED = Pattern.compile("PDF \\(ASCII braille\\): (.+)");
	private static final Pattern PEF_VOLUME = Pattern.compile("<volume[\\s>]");
	private static final Pattern PEF_PAGE = Pattern.compile("<page[\\s>/]");
	private final Wrapper<Map<String, Object>> overrideParameters = new Wrapper<>();
	@FXML private ScrollPane options;
	@FXML private VBox tools;
	@FXML private Button toggle;
	@FXML private VBox vbox;
	@FXML private Button applyButton;
	@FXML private CheckBox monitorCheckbox;
	@FXML private ProgressBar progress;
	@FXML private Label statusLabel;
	@FXML private Label engineLabel;
	@FXML private HBox progressRow;
	@FXML private Label progressPercent;
	@FXML private HBox logBox;
	@FXML private Button openLogButton;
	@FXML private Button openPdfButton;
	@FXML private Button editDocumentButton;
	@FXML private Button cancelButton;
	private final File input;
	private final BaseFolder outFolder;
	private boolean refreshRequested;
	private Set<UserOption> values;
	private boolean closing;
	private ExecutorService exeService;
	private BooleanProperty showOptions;
	private BooleanProperty canRequestUpdate;
	private String locale;
	// How the DAISY Pipeline converts the file (ODT and HTML files); empty if Dotify does.
	private final Optional<Route> pipelineRoute;
	// Word and ODT documents become DAISY XML first; it's kept here so it can be shown and edited.
	private final DaisyXml daisyXml;
	// What the next conversion converts: the document, or the edited DAISY XML (chosen in applyClicked)
	private volatile boolean convertEditedDaisyXml = false;
	private Consumer<File> onDaisyXml = f -> {};
	// The log of the latest conversion with the DAISY Pipeline, also if it failed.
	private volatile File conversionLog;
	// The braille file of the latest successful conversion (a temporary file), and how many
	// conversions have succeeded, so the result can be saved.
	private volatile File latestResult;
	private BooleanSupplier beforeApply = ()->true;
	// True while the source has been saved since the latest conversion and isn't watched
	private volatile boolean sourceChangedShown;
	private final ReadOnlyIntegerWrapper successfulConversions = new ReadOnlyIntegerWrapper(0);
	// The PDF the latest conversion saved, if any
	private volatile File latestPdf;
	// The conversion that is running, so it can be cancelled
	private volatile Task<DotifyResult> currentTask;
	// Set when Cancel is clicked before the conversion has started
	private volatile boolean cancelRequested;
	// False while a number in the converter panel isn't valid; then the conversion can't start
	private final BooleanProperty optionsValid = new SimpleBooleanProperty(true);

	/**
	 * Creates a new options controller.
	 * @param selected the input file
	 * @param tag target locale
	 * @param outputFormat output format
	 * @param options converter options
	 * @param onSuccess 	a function to call when conversion has completed successfully, the returned consumer 
	 * 						will be called if the result is updated.
	 * @throws IOException if an I/O error occurs
	 */
	public DotifyController(AnnotatedFile selected, String tag, FileDetails outputFormat, Map<String, Object> options, Function<File, Consumer<File>> onSuccess) throws IOException {
		try {
			FXMLLoader fxmlLoader = new FXMLLoader(getClass().getResource("Dotify.fxml"), Messages.getBundle());
			fxmlLoader.setRoot(this);
			fxmlLoader.setController(this);
			fxmlLoader.load();
		} catch (IOException e) {
			logger.log(Level.WARNING, "Failed to load view", e);
		}
		this.input = selected.getPath().toFile();
		this.locale = tag;
		this.pipelineRoute = PipelineOptions.route(selected);
		this.daisyXml = pipelineRoute.filter(DaisyXml::isUsedBy).isPresent() ? new DaisyXml(input) : null;
		editDocumentButton.setVisible(daisyXml != null);
		editDocumentButton.setManaged(daisyXml != null);
		logBox.setVisible(pipelineRoute.isPresent());
		logBox.setManaged(pipelineRoute.isPresent());
		// ODT and XHTML files are converted again only when the user clicks Apply, so editing and
		// saving the source doesn't start a conversion by itself.
		if (pipelineRoute.isPresent()) {
			monitorCheckbox.setSelected(false);
			// Converting a book takes a while, so it isn't offered for these documents.
			monitorCheckbox.setVisible(false);
			monitorCheckbox.setManaged(false);
		}
		applyButton.disableProperty().bind(optionsValid.not());
		engineLabel.setVisible(pipelineRoute.isPresent());
		engineLabel.setManaged(pipelineRoute.isPresent());
		engineLabel.setText(Messages.CONVERTER_USING.localize("DAISY Pipeline"));
		refreshRequested = false;
		closing = false;
		exeService = Executors.newWorkStealingPool();
		showOptions = new SimpleBooleanProperty(true);
		showOptions.addListener((o, ov, nv)->{
			if (nv.booleanValue()) {
				setBottom(tools);
				setCenter(this.options);
				toggle.setText("<");
				toggle.getTooltip().setText(Messages.TOOLTIP_HIDE_CONVERTER.localize());
			} else {
				setBottom(null);
				setCenter(null);
				toggle.setText(">");
				toggle.getTooltip().setText(Messages.TOOLTIP_SHOW_CONVERTER.localize());
			}		
		});
		// ODT and XHTML documents (DAISY Pipeline) wait for the user: the settings are shown first,
		// filled in from the template, and the first conversion starts with "Convert to braille".
		boolean waitForUser = pipelineRoute.isPresent();
		canRequestUpdate = new SimpleBooleanProperty(waitForUser);
		if (waitForUser) {
			setPipelineOptions(pipelineRoute.get(), options != null ? options : Collections.emptyMap());
			statusLabel.setText(Messages.CONVERTER_STATUS_CHOOSE_SETTINGS.localize());
			applyButton.setText(Messages.BUTTON_CONVERT_TO_BRAILLE.localize());
			applyButton.setDefaultButton(true);
			applyButton.getStyleClass().add("convert-first");
		} else {
			setRunning(0);
			overrideParameters.setValue(options);
		}
		Thread th;
		if (FeatureSwitch.PROCESS_FILE_SET.isOn()) {
			this.outFolder = BaseFolder.with(PathTools.createTempFolder());
			th = new Thread(new SourceDocumentWatcher(selected, outFolder, outputFormat, onSuccess));
		} else {
			this.outFolder = null;
			File outFile = File.createTempFile("brailleify", "."+outputFormat.getExtension());
			outFile.deleteOnExit();
			th = new Thread(new SourceDocumentWatcher(selected, outFile, outputFormat, onSuccess));
		}
		th.setDaemon(true);
		th.start();
		if (!waitForUser) {
			requestRefresh();
		}
	}
	
	/**
	 * Sets options.
	 * @param ts the task system
	 * @param opts the runner resultsList
	 * @param prvOpts the previous options
	 */
	public void setOptions(CompiledTaskSystem ts, List<RunnerResult> opts, Map<String, Object> prvOpts) {
		Map<String, Object> ui = getParams();
		clear();
		values = new HashSet<>();
		UserOption.Builder optBuilder = new UserOption.Builder(PRODUCT_LOCALE_KEY)
				.displayName(Messages.LABEL_TARGET_LOCALE.localize())
				.defaultValue(locale);
		SupportedLocales.list().stream()
			.map(v->new UserOptionValue.Builder(v.toLanguageTag()).displayName(v.getDisplayName()).build())
			.forEach(v->optBuilder.addValue(v));
		displayItems(Messages.LABEL_GENERAL.localize(),
				Arrays.asList(optBuilder.build()), 
				prvOpts);
		displayItems(ts.getName(), ts.getOptions(), prvOpts);
		if (opts!=null) {
			for (RunnerResult r : opts) {
				displayItems(r.getTask().getName(), r.getTask().getOptions(), prvOpts);
			}
		} else {
			for (InternalTask r : ts) {
				displayItems(r.getName(), r.getOptions(), prvOpts);
			}
		}
		setParams(ui);
	}
	
	private void displayItems(String title, List<UserOption> options, Map<String, Object> prvOpts) {
		displayItems(title, options, prvOpts, true);
	}

	/**
	 * Shows a group of options.
	 * @param sorted true to sort them by name (Dotify's options), false to keep the order given
	 */
	private void displayItems(String title, List<UserOption> options, Map<String, Object> prvOpts, boolean sorted) {
		if (options==null || options.isEmpty()) {
			return;
		}
		addGroupTitle(title);
		List<UserOption> shown = sorted
				? options.stream()
					.sorted((o1, o2) -> o1.getDisplayName().compareTo(o2.getDisplayName()))
					.collect(Collectors.toList())
				: options;
		for (UserOption o : shown) {
			addItem(o, prvOpts);
		}
	}
	
	private void addGroupTitle(String name) {
		Label label = new Label(name);
		label.getStyleClass().add("converter-group-title");
		VBox.setMargin(label, new Insets(0, 0, 10, 5));
		vbox.getChildren().add(label);
	}
	
	private void addItem(UserOption o, Map<String, Object> setOptions) {
		OptionItem item = new OptionItem(o, values.contains(o), setOptions.get(o.getKey()));
		vbox.getChildren().add(item);
		values.add(o);
	}
	
	private void clear() {
		vbox.getChildren().clear();
	}
	
	/**
	 * Gets the parameters.
	 * @return returns the parameters
	 */
	public Map<String, Object> getParams() {
		Map<String, Object> opts = new HashMap<>();
		for (Node n : vbox.getChildren()) {
			if (n instanceof OptionItem) {
				OptionItem o = (OptionItem)n;
				String value = o.getValue();
				if (value!=null&&!"".equals(value)) {
					opts.put(o.getKey(), value);
				}
				//TODO: warn if key already is included
			}
		}
		return opts;
	}
	
	public void setParams(Map<String, Object> opts) {
		Map<String, Object> optsCopy = new HashMap<>(opts);
		for (Node n : vbox.getChildren()) {
			if (n instanceof OptionItem) {
				OptionItem o = (OptionItem)n;
				Object value = optsCopy.remove(o.getKey());
				if (value!=null) {
					o.setValue(value.toString());
				}
			}
		}
		displayItems("Template", optsCopy.entrySet().stream()
				.map(v->new UserOption.Builder(v.getKey()).defaultValue("").addValue(new UserOptionValue.Builder(v.getValue().toString()).build()).build())
				.collect(Collectors.toList()), optsCopy);
	}
	
	@Override
	public void selectTemplateAndApply() {
		// Only Dotify's templates: Statped's settings aren't templates.
		TemplateView dialog = new TemplateView(input, true);
		dialog.initOwner(getScene().getWindow());
		dialog.initModality(Modality.APPLICATION_MODAL); 
		dialog.showAndWait();
		if (dialog.getSelectedConfiguration().isPresent()) {
			synchronized (overrideParameters) {
				overrideParameters.setValue(dialog.getSelectedConfiguration().get());
			}
			vbox.getChildren().clear();
			requestRefresh();
		}
	}

	@Override
	public void apply() {
		applyClicked();
	}

	/**
	 * Sets a check to run when the user clicks Apply, such as asking to save unsaved edits of the
	 * source document first. The conversion starts only if the check returns true.
	 * @param check the check
	 */
	void setBeforeApply(BooleanSupplier check) {
		this.beforeApply = check != null ? check : ()->true;
	}

	/**
	 * Converts again when the user clicks Apply, after the check set with {@link #setBeforeApply}.
	 */
	@FXML void applyClicked() {
		if (!optionsValid.get()) {
			return;
		}
		if (!beforeApply.getAsBoolean()) {
			return;
		}
		if (daisyXml != null) {
			Optional<Boolean> edited = chooseDaisyXml();
			if (!edited.isPresent()) {
				return;
			}
			convertEditedDaisyXml = edited.get();
		}
		requestRefresh();
	}

	/**
	 * Decides whether the next conversion of a Word or ODT document converts the document, or the
	 * DAISY XML the user edited. If both have changed since the XML was made, asks.
	 * @return true for the edited DAISY XML, false for the document, empty if the user cancelled
	 */
	private Optional<Boolean> chooseDaisyXml() {
		boolean xmlEdited = daisyXml.isEdited();
		if (!xmlEdited) {
			return Optional.of(false);
		}
		if (!daisyXml.documentChanged()) {
			return Optional.of(true);
		}
		ButtonType useDocument = new ButtonType(Messages.BUTTON_USE_DOCUMENT.localize(), ButtonBar.ButtonData.OTHER);
		ButtonType useXml = new ButtonType(Messages.BUTTON_USE_DAISY_XML.localize(), ButtonBar.ButtonData.OK_DONE);
		Alert alert = new Alert(AlertType.CONFIRMATION, Messages.MESSAGE_BOTH_CHANGED.localize(input.getName()),
				useXml, useDocument, ButtonType.CANCEL);
		alert.setHeaderText(Messages.MESSAGE_BOTH_CHANGED_HEADER.localize());
		if (getScene() != null) {
			alert.initOwner(getScene().getWindow());
		}
		Optional<ButtonType> answer = alert.showAndWait();
		if (answer.isPresent() && answer.get() == useXml) {
			return Optional.of(true);
		}
		if (answer.isPresent() && answer.get() == useDocument) {
			return Optional.of(false);
		}
		return Optional.empty();
	}

	/**
	 * Sets what to call with the DAISY XML file of a Word or ODT document, each time a conversion
	 * has made it from the document (also when the document is opened, if it was made before).
	 * @param action the action
	 */
	void setOnDaisyXml(Consumer<File> action) {
		this.onDaisyXml = action != null ? action : f -> {};
		if (daisyXml != null) {
			daisyXml.file().ifPresent(onDaisyXml);
		}
	}

	/**
	 * Opens the Word or ODT document in the computer's word processor, to edit it. When it's saved
	 * there, the converter panel says so, and Convert again converts the changed document.
	 */
	@FXML void editDocument() {
		openFile(input);
	}
	
	@Override
	public boolean getWatchSource() {
		return monitorCheckbox.selectedProperty().get();
	}

	@Override
	public void setWatchSource(boolean value) {
		monitorCheckbox.selectedProperty().set(value);
	}

	@Override
	public BooleanProperty watchSourceProperty() {
		return monitorCheckbox.selectedProperty();
	}

	@Override
	public boolean canWatchSource() {
		return !pipelineRoute.isPresent();
	}

	/**
	 * Templates are Dotify's, so they're only offered for documents converted with Dotify.
	 */
	@Override
	public boolean canUseTemplates() {
		return !pipelineRoute.isPresent();
	}

	
	@FXML void requestRefresh() {
		cancelRequested = false;
		refreshRequested = true;
		canRequestUpdate.set(false);
		setRunning(0);
	}
	
	@Override
	public final boolean getShowOptions() {
		return showOptions.get();
	}

	@Override
	public final void setShowOptions(boolean value) {
		showOptions.set(value);
	}

	@FXML public void toggleOptions() {
		setShowOptions(getBottom()!=tools);
	}
	
	@Override
	public BooleanProperty showOptionsProperty() {
		return showOptions;
	}
	
	@Override public void saveTemplate() {
		TemplateDetailsView dialog = new TemplateDetailsView();
		dialog.initOwner(this.getScene().getWindow());
		dialog.initModality(Modality.APPLICATION_MODAL); 
		dialog.showAndWait();
		if (dialog.getResult().isPresent()) {
			NameDesc nameDesc = dialog.getResult().get();
			Singleton.getInstance().getConfigurationsCatalog().addConfiguration(nameDesc.getName(), nameDesc.getDesc(), getParams());
		}
	}
	
	boolean isWatching() {
		return monitorCheckbox.isSelected();
	}
	
	boolean refreshRequested() {
		if (refreshRequested) {
			refreshRequested = false;
			return true;
		}
		return false;
	}
	
	void setRunning(double p) {
		boolean running = p<1&&p>=0;
		Platform.runLater(()->{
			boolean determinate = FeatureSwitch.REPORT_PROGRESS.isOn() && p>0;
			progress.setProgress(determinate?p:(running?ProgressIndicator.INDETERMINATE_PROGRESS:1));
			progressRow.setVisible(running);
			progressRow.setManaged(running);
			applyButton.setVisible(!running);
			boolean cancellable = running && pipelineRoute!=null && pipelineRoute.isPresent();
			cancelButton.setVisible(cancellable);
			cancelButton.setManaged(cancellable);
			if (running) {
				statusLabel.getStyleClass().removeAll("failed", "attention");
				progressPercent.setText(determinate?Math.round(p*100)+" %":"");
				boolean pipeline = pipelineRoute!=null && pipelineRoute.isPresent();
				statusLabel.setText(runningStatus(pipeline, PipelineEngine.isStarted(), p).localize());
			}
		});
	}

	/**
	 * What the converter is doing while a conversion runs.
	 * <ul>
	 * <li>DAISY Pipeline: starting the Pipeline (only the first conversion), then preparing the
	 * document (Statped's stylesheets or odt2daisy), then converting it to braille (the Pipeline
	 * script, from {@link PipelineEngine#PREPARED}).</li>
	 * <li>Dotify: preparing, then converting once there's progress.</li>
	 * </ul>
	 * @param pipeline true if the DAISY Pipeline converts the document
	 * @param pipelineStarted true if the DAISY Pipeline has been started
	 * @param progress the progress from 0 to 1
	 * @return the status
	 */
	static Messages runningStatus(boolean pipeline, boolean pipelineStarted, double progress) {
		if (!pipeline) {
			return progress > 0 ? Messages.CONVERTER_STATUS_CONVERTING : Messages.CONVERTER_STATUS_PREPARING;
		}
		if (!pipelineStarted) {
			return Messages.CONVERTER_STATUS_STARTING_PIPELINE;
		}
		return progress < PipelineEngine.PREPARED ? Messages.CONVERTER_STATUS_PREPARING : Messages.CONVERTER_STATUS_CONVERTING;
	}

	/**
	 * Shows which DAISY Pipeline and script convert the file, taken from the converter's report
	 * ("Produced by DAISY Pipeline 1.15.5, script html-to-pef 10.0.1").
	 * @param message a message from the converter
	 */
	private void showEngine(String message) {
		Matcher m = PRODUCED_BY.matcher(message);
		if (m.matches()) {
			String engine = m.group(1);
			Platform.runLater(()->engineLabel.setText(Messages.CONVERTER_USING.localize(engine)));
		}
		Matcher pdf = PDF_SAVED.matcher(message);
		if (pdf.matches()) {
			latestPdf = new File(pdf.group(1));
		}
	}

	/**
	 * Says how big the braille result is: the number of volumes and pages in the PEF file.
	 * @param pef the PEF file
	 * @return the summary, or nothing if the file can't be read
	 */
	static Optional<String> summarize(File pef) {
		try {
			String xml = new String(Files.readAllBytes(pef.toPath()), StandardCharsets.UTF_8);
			long volumes = PEF_VOLUME.matcher(xml).results().count();
			long pages = PEF_PAGE.matcher(xml).results().count();
			if (pages == 0) {
				return Optional.empty();
			}
			return Optional.of(Messages.CONVERTER_SUMMARY.localize(Math.max(volumes, 1), pages));
		} catch (IOException | RuntimeException e) {
			logger.log(Level.FINE, "Could not summarize " + pef, e);
			return Optional.empty();
		}
	}

	/**
	 * Says in the converter tools that the source was saved since the latest conversion, so the
	 * braille is out of date until the user clicks Apply.
	 */
	private void showSourceChanged() {
		Platform.runLater(()->{
			statusLabel.getStyleClass().remove("failed");
			if (!statusLabel.getStyleClass().contains("attention")) {
				statusLabel.getStyleClass().add("attention");
			}
			statusLabel.setText(Messages.CONVERTER_STATUS_SOURCE_CHANGED.localize(input.getName()));
		});
	}

	/**
	 * Shows the outcome of the latest conversion in the converter tools.
	 * @param succeeded true if the conversion succeeded
	 */
	private void setFinished(boolean succeeded) {
		setFinished(succeeded, Optional.empty());
	}

	/**
	 * Shows the outcome of the latest conversion in the converter tools.
	 * @param succeeded true if the conversion succeeded
	 * @param summary how big the result is, shown after a successful conversion
	 */
	private void setFinished(boolean succeeded, Optional<String> summary) {
		setRunning(1);
		Platform.runLater(()->{
			statusLabel.getStyleClass().remove("attention");
			if (succeeded) {
				statusLabel.getStyleClass().remove("failed");
				String done = Messages.CONVERTER_STATUS_DONE.localize(
						LocalTime.now().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)));
				statusLabel.setText(summary.map(v -> v + System.lineSeparator() + done).orElse(done));
			} else {
				if (!statusLabel.getStyleClass().contains("failed")) {
					statusLabel.getStyleClass().add("failed");
				}
				statusLabel.setText(Messages.CONVERTER_STATUS_FAILED.localize());
			}
		});
	}
	
	/**
	 * Says in the converter tools that the conversion was cancelled.
	 */
	private void setCancelled() {
		setRunning(1);
		Platform.runLater(()->{
			statusLabel.getStyleClass().removeAll("attention", "failed");
			statusLabel.setText(Messages.CONVERTER_STATUS_CANCELLED.localize());
		});
	}

	/**
	 * Stops the running conversion. The braille from the previous conversion, if any, is kept.
	 */
	@FXML void cancelConversion() {
		cancelRequested = true;
		Task<DotifyResult> task = currentTask;
		if (task != null) {
			task.cancel(true);
		}
	}

	public void closing() {
		closing = true;
		if (canRequestUpdate.get()) {
			new Thread(()->{
				deleteOutputFolder();
			}).start();
		}
	}
	
	private void deleteOutputFolder() {
		if (outFolder==null) {
			return;
		}
		int maxTries = 9;
		for (int tries = 0; tries<=maxTries; tries++) {
			try {
				PathTools.deleteRecursive(outFolder.getPath());
				logger.info("Deleted folder: " + outFolder.getPath());
				break;
			} catch (IOException e) {
				if (tries==maxTries) {
					logger.log(Level.WARNING, "Failed to clean up temporary folder: " + outFolder.getPath(), e);
				} else {
					if (logger.isLoggable(Level.FINE)) {
						logger.log(Level.FINE, "Failed to clean up temporary folder: " + outFolder.getPath(), e);
					}
					try {
						Thread.sleep(500);
					} catch (InterruptedException e2) {
						Thread.currentThread().interrupt();
						break;
					}
				}
			}
		}		
	}

	class SourceDocumentWatcher extends DocumentWatcher {
		private final AnnotatedFile annotatedInput;
		private final File outputFile;
		private final BaseFolder outputFolder;
		private final FileDetails outputFormat;
		// notify a caller about changes to the result file
		private final Function<File, Consumer<File>> onSuccess;
		private Consumer<File> resultWatcher = null;
		private boolean isRunning = false;

		SourceDocumentWatcher(AnnotatedFile input, File output, FileDetails outputFormat, Function<File, Consumer<File>> onSuccess) {
			super(input.getPath().toFile());
			this.annotatedInput = input;
			this.outputFile = output;
			this.outputFolder = null;
			this.outputFormat = outputFormat;
			this.onSuccess = onSuccess;
		}
		
		SourceDocumentWatcher(AnnotatedFile input, BaseFolder output, FileDetails outputFormat, Function<File, Consumer<File>> onSuccess) {
			super(input.getPath().toFile());
			this.annotatedInput = input;
			this.outputFile = null;
			this.outputFolder = output;
			this.outputFormat = outputFormat;
			this.onSuccess = onSuccess;
		}

		@Override
		boolean shouldMonitor() {
			return super.shouldMonitor() && !closing;
		}

		@Override
		boolean shouldPerformAction() {
			boolean changed = super.shouldPerformAction();
			if (changed && !isWatching() && !isRunning && !sourceChangedShown) {
				sourceChangedShown = true;
				showSourceChanged();
			}
			return !isRunning && ((changed && isWatching()) || refreshRequested());
		}

		@Override
		void performAction() {
			try {
				isRunning = true;
				sourceChangedShown = false;
				latestPdf = null;
				Platform.runLater(()->{
					openPdfButton.setVisible(false);
					openPdfButton.setManaged(false);
				});
				setRunning(0);
				Map<String, Object> opts;
				// Using a local variable as intermediary storage here to avoid synchronization
				// on the else statement
				Map<String, Object> overrides = null;
				synchronized(overrideParameters) {
					overrides = overrideParameters.getValue();
					overrideParameters.setValue(null);
				}
				if (overrides!=null) {
					opts = overrides;
				} else {
					opts = getParams();
				}
				Task<DotifyResult> dt;
				String loc = Optional.ofNullable(opts.get(PRODUCT_LOCALE_KEY)).map(v->v.toString()).orElse(locale);
				if (pipelineRoute.isPresent() && outputFile!=null) {
					dt = new PipelineFileTask(pipelineRoute.get(), annotatedInput, outputFile, opts);
				} else if (outputFile!=null) {
					dt = new DotifyFileTask(annotatedInput, outputFile, loc, outputFormat, opts);
				} else if (outputFolder!=null) {
					dt = new DotifyFileSetTask(annotatedInput, outputFolder, loc, outputFormat, opts);
				} else {
					throw new AssertionError("Error in code");
				}
				currentTask = dt;
				dt.setOnCancelled(ev->{
					isRunning = false;
					currentTask = null;
					setCancelled();
					canRequestUpdate.set(true);
					logger.info("The conversion was cancelled.");
				});
				if (cancelRequested) {
					// Cancel was clicked before the conversion started.
					dt.cancel(true);
					return;
				}
				dt.setOnFailed(ev->{
					isRunning = false;
					currentTask = null;
					setFinished(false);
					canRequestUpdate.set(true);
					logger.log(Level.WARNING, "Update failed.", dt.getException());
					if (pipelineRoute.isPresent()) {
						showPipelineFailure(dt.getException());
					} else {
						Alert alert = new Alert(AlertType.ERROR, dt.getException().toString(), ButtonType.OK);
						alert.showAndWait();
					}
				});
				dt.setOnSucceeded(ev -> {
					Platform.runLater(() -> {
						DotifyResult dr = dt.getValue();
						if (outputFile!=null) {
							latestResult = outputFile;
						}
						if (onSuccess!=null) {
							if (outputFile!=null) {
								applyResultWatcher(outputFile);
							} else if (outputFolder!=null) {
								dr.getFileSet().ifPresent(v->applyResultWatcher(v.getManifest().getPath().toFile()));
							} else {
								throw new AssertionError("Error in code");
							}
						}
						if (pipelineRoute.isPresent()) {
							setPipelineOptions(pipelineRoute.get(), opts);
						} else {
							setOptions(dr.getTaskSystem(), dr.getResults(), opts);
						}
						setFinished(true, dr.getSummary());
						if (daisyXml != null && dt instanceof PipelineFileTask && !((PipelineFileTask) dt).fromEditedXml) {
							// The DAISY XML was made from the document again: show it.
							daisyXml.madeFromDocument(((PipelineFileTask) dt).documentStamp);
							daisyXml.file().ifPresent(onDaisyXml);
						}
						successfulConversions.set(successfulConversions.get()+1);
						if (applyButton.getStyleClass().remove("convert-first")) {
							applyButton.setText(Messages.BUTTON_APPLY.localize());
							applyButton.setDefaultButton(false);
						}
						File pdf = latestPdf;
						boolean hasPdf = pdf != null && pdf.isFile();
						openPdfButton.setVisible(hasPdf);
						openPdfButton.setManaged(hasPdf);
						currentTask = null;
						isRunning = false;
						canRequestUpdate.set(true);
						if (closing) {
							deleteOutputFolder();
						}
					});
				});
				exeService.submit(dt);
			} catch (Exception e) { 
				logger.log(Level.SEVERE, "A severe error occurred.", e);
			}
		}
		
		private void applyResultWatcher(File f) {
			if (resultWatcher==null) {
				// Create it
				resultWatcher = onSuccess.apply(f);
			}
			resultWatcher.accept(f);
		}
	}
	
	private abstract class DotifyTaskBase extends Task<DotifyResult> {
		protected final AnnotatedFile inputFile;
		protected final String locale;
		protected final FileDetails outputFormat;
		protected final Map<String, Object> params;
		
		DotifyTaskBase(AnnotatedFile inputFile, String locale, FileDetails outputFormat, Map<String, Object> params) {
			this.inputFile = inputFile;
			this.locale = locale;
			this.outputFormat = outputFormat;
			this.params = new HashMap<>(params);
			this.params.put("systemName", BuildInfo.NAME);
			this.params.put("systemBuild", BuildInfo.BUILD);
			this.params.put("systemRelease", BuildInfo.VERSION);
			this.params.put("conversionDate", new Date().toString());
			this.params.put("allows-ending-volume-on-hyphen", "false");
		}
		
		protected TaskSystem makeTaskSystem() throws TaskSystemFactoryException {
			String inputFormat = getFormatString(inputFile);
			TaskSystem ts = TaskSystemFactoryMaker.newInstance().newTaskSystem(inputFormat, outputFormat.getFormatName(), locale);
			logger.info("About to run with parameters " + params);
			logger.info("Thread: " + Thread.currentThread().getThreadGroup());
			return ts;
		}
		
		protected CompiledTaskSystem setupTaskSystem(TaskSystem ts) throws TaskSystemException {
			CompiledTaskSystem tl = ts.compile(params);
			if (vbox.getChildren().isEmpty()) {
				Platform.runLater(()->{
					setOptions(tl, null, params);
				});
			}
			return tl;
		}
		
		protected TaskRunner makeTaskRunner(TaskSystem ts) {
			return TaskRunner.withName(ts.getName())
				.addProgressListener(v->setRunning(v.getProgress()))
				.build();
		}
		
		//FIXME: Duplicated from Dotify CLI. If this function is needed to run Dotify, find a home for it
		private String getFormatString(AnnotatedFile f) {
			if (f.getFormatName()!=null) {
				return f.getFormatName();
			} else if (f.getExtension()!=null) {
				return f.getExtension();
			} else if (f.getMediaType()!=null) {
				return f.getMediaType();
			} else {
				return null;
			}
		}
	}

	private class DotifyFileTask extends DotifyTaskBase {
		private final File outputFile;

		DotifyFileTask(AnnotatedFile inputFile, File outputFile, String locale, FileDetails outputFormat, Map<String, Object> params) {
			super(inputFile, locale, outputFormat, params);
			this.outputFile = outputFile;
		}

		@Override
		protected DotifyResult call() throws Exception {
			TaskSystem ts = makeTaskSystem();
			CompiledTaskSystem tl = setupTaskSystem(ts);
			DotifyResult result = new DotifyResult(tl, makeTaskRunner(ts).runTasks(inputFile, outputFile, tl));
			return "pef".equalsIgnoreCase(outputFormat.getExtension()) ? result.withSummary(summarize(outputFile)) : result;
		}

	}
	
	private class DotifyFileSetTask extends DotifyTaskBase {
		private final BaseFolder outputFile;

		DotifyFileSetTask(AnnotatedFile inputFile, BaseFolder outputFile, String locale, FileDetails outputFormat, Map<String, Object> params) {
			super(inputFile, locale, outputFormat, params);
			this.outputFile = outputFile;
		}

		@Override
		protected DotifyResult call() throws Exception {
			TaskSystem ts = makeTaskSystem();
			CompiledTaskSystem tl = setupTaskSystem(ts);
			return new DotifyResult(tl, makeTaskRunner(ts).runTasks(FileSetMaker.newInstance().create(inputFile, params), outputFile, "result."+outputFormat.getExtension(), tl));
		}

	}

	/**
	 * Shows why a conversion with the DAISY Pipeline failed, where its log is, and offers to open
	 * the log.
	 */
	private void showPipelineFailure(Throwable error) {
		File log = conversionLog;
		String message = error.getMessage() != null ? error.getMessage() : error.toString();
		// The converter adds the log's location at the end; it's shown separately below.
		message = message.replaceAll("\\s*Log: .*$", "");
		ButtonType openLog = new ButtonType(Messages.BUTTON_OPEN_CONVERSION_LOG.localize());
		Alert alert = log != null
				? new Alert(AlertType.ERROR, "", openLog, ButtonType.OK)
				: new Alert(AlertType.ERROR, "", ButtonType.OK);
		alert.setHeaderText(Messages.MESSAGE_CONVERSION_FAILED.localize());
		Label text = new Label(message + (log != null
				? System.lineSeparator() + System.lineSeparator() + Messages.MESSAGE_CONVERSION_LOG_LOCATION.localize(log)
				: ""));
		text.setWrapText(true);
		text.setPrefWidth(560);
		text.setMinHeight(Region.USE_PREF_SIZE);
		alert.getDialogPane().setContent(text);
		alert.getDialogPane().setPrefWidth(600);
		alert.setResizable(true);
		if (getScene() != null) {
			alert.initOwner(getScene().getWindow());
		}
		if (alert.showAndWait().filter(openLog::equals).isPresent()) {
			openConversionLog();
		}
	}

	/**
	 * Opens the latest conversion log in the computer's default program for it.
	 */
	@FXML void openConversionLog() {
		openFile(conversionLog);
	}

	/**
	 * Opens the PDF the latest conversion saved in the computer's default program for PDFs.
	 */
	@FXML void openPdf() {
		openFile(latestPdf);
	}

	private void openFile(File file) {
		if (file == null || !file.isFile()) {
			return;
		}
		// Desktop calls are made off the JavaFX application thread.
		new Thread(()->{
			try {
				if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
					throw new IOException("Opening files isn't supported on this computer");
				}
				Desktop.getDesktop().open(file);
			} catch (IOException | RuntimeException e) {
				logger.log(Level.WARNING, "Could not open " + file, e);
				Platform.runLater(()->{
					Alert alert = new Alert(AlertType.ERROR, Messages.MESSAGE_OPEN_FILE_FAILED.localize(file, e.getMessage()), ButtonType.OK);
					if (getScene() != null) {
						alert.initOwner(getScene().getWindow());
					}
					alert.showAndWait();
				});
			}
		}, "brailleify-open-file").start();
	}

	private void setConversionLog(File log) {
		conversionLog = log;
		Platform.runLater(()->openLogButton.setDisable(log == null));
	}

	/**
	 * Shows the options for converting with the DAISY Pipeline.
	 * @param prvOpts the previous options
	 */
	private void setPipelineOptions(Route route, Map<String, Object> prvOpts) {
		Map<String, Object> ui = getParams();
		clear();
		values = new HashSet<>();
		displayItems(PipelineOptions.title(route), PipelineOptions.userOptions(route), prvOpts, false);
		setParams(ui);
		// Numbers are checked as they're typed, and the conversion can't start while one is wrong.
		for (Node n : vbox.getChildren()) {
			if (n instanceof OptionItem) {
				OptionItem item = (OptionItem)n;
				if (PipelineOptions.isNumber(item.getKey())) {
					item.setValidator(v -> PipelineOptions.checkNumber(item.getKey(), v));
					item.validProperty().addListener((o, ov, nv) -> updateOptionsValid());
				}
			}
		}
		updateOptionsValid();
	}

	/**
	 * The settings shown in the converter panel, in order.
	 * @return the settings
	 */
	List<OptionItem> optionItems() {
		return vbox.getChildren().stream()
				.filter(n -> n instanceof OptionItem)
				.map(n -> (OptionItem)n)
				.collect(Collectors.toList());
	}

	private void updateOptionsValid() {
		optionsValid.set(vbox.getChildren().stream()
				.filter(n -> n instanceof OptionItem)
				.allMatch(n -> ((OptionItem)n).validProperty().get()));
	}

	/**
	 * Converts a file to PEF with the DAISY Pipeline: ODT the way luisterpunt-bulktool does, HTML
	 * the way Statped's bok_to_pef does.
	 */
	private class PipelineFileTask extends Task<DotifyResult> {
		private final Route route;
		private final AnnotatedFile inputFile;
		private final File outputFile;
		private final Map<String, Object> params;

		// True if the edited DAISY XML is converted instead of the document (Word and ODT)
		private final boolean fromEditedXml;
		// When the document was last changed, as the conversion starts
		private final long documentStamp;

		PipelineFileTask(Route route, AnnotatedFile inputFile, File outputFile, Map<String, Object> params) {
			this.fromEditedXml = daisyXml != null && convertEditedDaisyXml;
			this.documentStamp = inputFile.getPath().toFile().lastModified();
			this.route = route;
			this.inputFile = inputFile;
			this.outputFile = outputFile;
			this.params = new HashMap<>(params);
		}

		@Override
		protected DotifyResult call() throws Exception {
			if (vbox.getChildren().isEmpty()) {
				Platform.runLater(()->setPipelineOptions(route, params));
			}
			if (!PipelineEngine.isAvailable()) {
				throw new IOException(Messages.MESSAGE_PIPELINE_MISSING.localize());
			}
			Map<String, String> options = new LinkedHashMap<>(PipelineOptions.toPipelineOptions(route, params));
			if (daisyXml != null) {
				options.putAll(daisyXml.optionsFor(fromEditedXml));
			}
			logger.info("About to convert " + inputFile.getPath() + " with the DAISY Pipeline, options " + options);
			// Starts the Pipeline on first use, which takes a few seconds.
			// The messages include the conversion report (Pipeline version, options used, options
			// not supported) and the location of the conversion log; they appear in the console.
			PipelineEngine.getInstance().convert(route, inputFile.getPath().toFile(), outputFile, options,
					m->{logger.info(m); showEngine(m);},
					// A cancelled conversion may still report progress until it stops; it's ignored.
					p->{if (!isCancelled()) setRunning(Math.min(p, 0.99));},
					log->setConversionLog(log));
			return new DotifyResult(null, Collections.<RunnerResult>emptyList()).withSummary(summarize(outputFile));
		}
	}

	private static class DotifyResult {
		private final CompiledTaskSystem taskSystem;
		private final List<RunnerResult> resultsList;
		private final Optional<FileSet> fileSet;
		private Optional<String> summary = Optional.empty();

		private DotifyResult(CompiledTaskSystem taskSystem, List<RunnerResult> results) {
			this.taskSystem = taskSystem;
			this.resultsList = results;
			this.fileSet = Optional.empty();
		}
		
		private DotifyResult(CompiledTaskSystem taskSystem, RunnerResults results) {
			this.taskSystem = taskSystem;
			this.resultsList = results.getResults();
			this.fileSet = results.getFileSet();
		}

		private CompiledTaskSystem getTaskSystem() {
			return taskSystem;
		}

		private List<RunnerResult> getResults() {
			return resultsList;
		}
		
		private Optional<FileSet> getFileSet() {
			return fileSet;
		}

		private DotifyResult withSummary(Optional<String> summary) {
			this.summary = summary;
			return this;
		}

		private Optional<String> getSummary() {
			return summary;
		}
	}

	/**
	 * Gets the source document.
	 * @return the file being converted
	 */
	public File getInput() {
		return input;
	}

	/**
	 * Gets the braille file of the latest successful conversion. It's a temporary file; save a copy
	 * to keep it.
	 * @return the file, or nothing if no conversion has succeeded yet (or the result is a file set)
	 */
	public Optional<File> getLatestResult() {
		return Optional.ofNullable(latestResult);
	}

	/**
	 * The number of conversions that have succeeded. It goes up by one each time the braille file
	 * is written again, on the JavaFX application thread.
	 * @return the property
	 */
	public ReadOnlyIntegerProperty successfulConversionsProperty() {
		return successfulConversions.getReadOnlyProperty();
	}

	@Override
	public ReadOnlyBooleanProperty isIdleProperty() {
		return canRequestUpdate;
	}

	@Override
	public boolean getIsIdle() {
		return canRequestUpdate.get();
	}

}
