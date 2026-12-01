package application.ui.preview;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.daisy.dotify.studio.api.Converter;
import org.daisy.dotify.studio.api.DocumentPosition;
import org.daisy.dotify.studio.api.Editor;
import org.daisy.dotify.studio.api.ExportAction;
import org.daisy.dotify.studio.api.OpenableEditor;
import org.daisy.dotify.studio.api.PreviewMaker;
import org.daisy.dotify.studio.api.SearchCapabilities;
import org.daisy.dotify.studio.api.SearchOptions;
import org.daisy.streamline.api.media.AnnotatedFile;
import org.daisy.streamline.api.media.FileDetails;
import org.daisy.streamline.api.validity.ValidationReport;

import application.common.FeatureSwitch;
import application.common.Settings;
import application.common.Settings.Keys;
import application.l10n.Messages;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableObjectValue;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.layout.BorderPane;
import javafx.stage.FileChooser.ExtensionFilter;
import javafx.stage.Window;

public class EditorWrapperController extends BorderPane implements Editor {
	private final Editor impl;
	private final DotifyController dotify;
	private final ObservableBooleanValue canEmboss;
	private final ObservableBooleanValue canSaveAs;
	// Above the preview of a converted document: the braille file's name and a Save button
	private final ConvertedFileBar convertedFileBar;
	
	private EditorWrapperController(Editor impl, DotifyController converter, boolean resultIsPef) {
		this.impl = impl;
		this.dotify = converter;
		this.canSaveAs = dotify!=null ? dotify.isIdleProperty().and(impl.canSaveAs()):impl.canSaveAs();
		this.canEmboss = dotify!=null ? dotify.isIdleProperty().and(impl.canEmboss()):impl.canEmboss();
		setLeft(dotify);
		// The name of the braille file and a button to save it, above the preview
		this.convertedFileBar = dotify!=null && resultIsPef && !FeatureSwitch.PROCESS_FILE_SET.isOn()
				? new ConvertedFileBar(dotify) : null;
	}

	public static EditorWrapperController newInstance(AnnotatedFile selected, Map<String, Object> options) {
		PreviewMaker previewMaker = PreviewMaker.newInstance();
		DotifyController dotify = null;
		Editor prv;
		boolean resultIsPef = false;
		if (options!=null) {
			FileDetails previewDetails = FeatureSwitch.SELECT_OUTPUT_FORMAT.isOn()?
					FileDetailsCatalog.forMediaType(Settings.getSettings().getConvertTargetFormat())
					:FileDetailsCatalog.PEF_FORMAT;
			resultIsPef = FileDetailsCatalog.PEF_FORMAT.getMediaType().equals(previewDetails.getMediaType());
			OpenableEditor pr = previewMaker.newPreview(previewDetails).orElse(null);
			if (pr != null && PipelineOptions.route(selected).filter(DaisyXml::isUsedBy).isPresent()) {
				// Word and ODT documents: the second tab shows the DAISY XML the document becomes,
				// for editing, once the first conversion has made it.
				SourcePreviewController withXml = new SourcePreviewController();
				withXml.openWithLaterSource(pr, Messages.LABEL_DAISY_XML_TAB.localize(),
						Messages.LABEL_DAISY_XML_PLACEHOLDER.localize());
				prv = withXml;
			} else {
				prv = getEditor(selected, pr);
			}
			try {
				String tag = Settings.getSettings().getString(Keys.locale, Locale.getDefault().toLanguageTag());
				dotify = new DotifyController(selected, tag, previewDetails, options, f ->
				{
					return pr.open(f);
				});
			} catch (IOException e) {
				e.printStackTrace();
			}
		} else {
			OpenableEditor pr = previewMaker.newPreview(selected).filter(v->!(v instanceof EditorController)).orElse(null);
			prv = getEditor(selected, pr);
			if (pr!=null) {
				pr.open(selected.getPath().toFile());
			}
		}
		EditorWrapperController ret = new EditorWrapperController(prv, dotify, resultIsPef);
		if (dotify!=null && prv instanceof SourcePreviewController) {
			SourcePreviewController source = (SourcePreviewController)prv;
			dotify.setBeforeApply(()->askToSaveSource(source, ret));
			dotify.setOnDaisyXml(source::showSource);
		}
		if (ret.convertedFileBar!=null) {
			BorderPane preview = new BorderPane(prv.getNode());
			preview.setTop(ret.convertedFileBar);
			ret.setCenter(preview);
		} else {
			ret.setCenter(prv.getNode());
		}
		return ret;
	}
	
	private static Editor getEditor(AnnotatedFile selected, OpenableEditor pr) {
		if (EditorController.supportsFormat(selected)) {
			if (pr==null) {
				EditorController prv = new EditorController();
				prv.load(selected.getPath().toFile(), FormatChecker.isXML(selected));
				return prv;
			} else {
				SourcePreviewController prv = new SourcePreviewController();
				prv.open(selected, pr);
				return prv;
			}
		} else {
			return pr;
		}
	}

	/**
	 * If the source document has unsaved edits, asks whether to save them before converting,
	 * because the conversion reads the saved file.
	 * @return true if the conversion should go ahead
	 */
	private static boolean askToSaveSource(SourcePreviewController source, Node owner) {
		if (!source.hasUnsavedSourceChanges()) {
			return true;
		}
		ButtonType saveAndConvert = new ButtonType(Messages.BUTTON_SAVE_AND_CONVERT.localize(), ButtonData.YES);
		ButtonType convertOnly = new ButtonType(Messages.BUTTON_CONVERT_WITHOUT_SAVING.localize(), ButtonData.NO);
		Alert alert = new Alert(AlertType.CONFIRMATION, Messages.MESSAGE_SOURCE_UNSAVED.localize(),
				saveAndConvert, convertOnly, ButtonType.CANCEL);
		alert.setHeaderText(Messages.MESSAGE_SOURCE_UNSAVED_HEADER.localize());
		if (owner.getScene() != null) {
			alert.initOwner(owner.getScene().getWindow());
		}
		Optional<ButtonType> answer = alert.showAndWait();
		if (answer.filter(saveAndConvert::equals).isPresent()) {
			source.saveSource();
			return true;
		}
		return answer.filter(convertOnly::equals).isPresent();
	}

	/**
	 * Gets the bar above the preview of a converted document.
	 * @return the bar, or null if this isn't a converted document with a braille result
	 */
	ConvertedFileBar getConvertedFileBar() {
		return convertedFileBar;
	}

	/**
	 * Returns true if this is a converted document whose latest braille hasn't been saved.
	 * @return true if the braille would be lost when the document is closed
	 */
	public boolean hasUnsavedBraille() {
		return convertedFileBar != null && convertedFileBar.needsSaving();
	}

	/**
	 * Asks where to save the latest braille file and saves it.
	 * @return true if it was saved
	 */
	public boolean saveBraille() {
		return convertedFileBar != null && convertedFileBar.save();
	}

	@Override
	public ObservableBooleanValue canSave() {
		return impl.canSave();
	}
	
	@Override
	public ObservableBooleanValue canSaveAs() {
		return canSaveAs;
	}

	@Override
	public void save() {
		impl.save();
	}

	@Override
	public boolean saveAs(File f) throws IOException {
		return impl.saveAs(f);
	}

	@Override
	public void closing() {
		impl.closing();
		if (dotify!=null) {
			dotify.closing();
		}
	}

	@Override
	public ReadOnlyStringProperty urlProperty() {
		return impl.urlProperty();
	}

	@Override
	public List<ExtensionFilter> getSaveAsFilters() {
		return impl.getSaveAsFilters();
	}

	@Override
	public void reload() {
		impl.reload();
	}

	@Override
	public ObservableBooleanValue canEmboss() {
		return canEmboss;
	}

	@Override
	public void showEmbossDialog() {
		impl.showEmbossDialog();
	}

	@Override
	public void toggleView() {
		impl.toggleView();
	}
	
	@Override
	public void toggleViewingMode() {
		impl.toggleViewingMode();
	}

	@Override
	public ReadOnlyBooleanProperty toggleViewProperty() {
		return impl.toggleViewProperty();
	}

	@Override
	public ReadOnlyBooleanProperty modifiedProperty() {
		return impl.modifiedProperty();
	}

	/**
	 * Gets the options of this editor.
	 * @return returns the options.
	 */
	public Map<String, Object> getOptions() {
		return dotify!=null
				&& impl.canSave().get()?
						dotify.getParams():null;
	}

	@Override
	public void activate() {
		impl.activate();
	}

	@Override
	public Node getNode() {
		return this;
	}

	@Override
	public void export(Window ownerWindow, ExportAction action) throws IOException {
		impl.export(ownerWindow, action);
	}

	@Override
	public ObservableObjectValue<FileDetails> fileDetails() {
		return impl.fileDetails();
	}

	@Override
	public Optional<Converter> getConverter() {
		return Optional.ofNullable(dotify);
	}

	@Override
	public ObservableObjectValue<Optional<ValidationReport>> validationReport() {
		return impl.validationReport();
	}

	@Override
	public boolean scrollTo(DocumentPosition msg) {
		return impl.scrollTo(msg);
	}

	@Override
	public boolean findNext(String text, SearchOptions opts) {
		return impl.findNext(text, opts);
	}

	@Override
	public void replace(String replace) {
		impl.replace(replace);
	}

	@Override
	public ObservableObjectValue<SearchCapabilities> searchCapabilities() {
		return impl.searchCapabilities();
	}

	@Override
	public String getSelectedText() {
		return impl.getSelectedText();
	}

}
