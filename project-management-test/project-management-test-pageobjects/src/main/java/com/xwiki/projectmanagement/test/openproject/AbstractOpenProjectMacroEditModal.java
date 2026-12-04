/*
 * See the NOTICE file distributed with this work for additional
 * information regarding copyright ownership.
 *
 * This is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation; either version 2.1 of
 * the License, or (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this software; if not, write to the Free
 * Software Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA
 * 02110-1301 USA, or see the FSF site: http://www.fsf.org.
 */
package com.xwiki.projectmanagement.test.openproject;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import org.openqa.selenium.By;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.xwiki.ckeditor.test.po.CKEditor;
import org.xwiki.ckeditor.test.po.MacroDialogEditModal;
import org.xwiki.ckeditor.test.po.MacroDialogSelectModal;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.test.ui.TestUtils;
import org.xwiki.test.ui.po.SuggestInputElement;
import org.xwiki.test.ui.po.editor.WYSIWYGEditPage;

/**
 * Common behavior of the edit modals of the Project Management macros.
 *
 * @version $Id$
 * @since 1.3.0-rc-2
 */
public abstract class AbstractOpenProjectMacroEditModal extends MacroDialogEditModal
{
    private static final String INSTANCE_PARAMETER = "instance";

    private static final String PRESET_PARAMETER = "presetId";

    private static final String SOURCE_PARAMETER = "source";

    private static final String FILTERS_GROUP = "filters";

    private static final String PANE_ID_PREFIX = "macroParameterTreeNode-";

    private static final String CLASS = "class";

    private static final String WIDGET_WRAPPER = "[data-cke-widget-wrapper]";

    private static final By PROPERTIES_LOADING = By.cssSelector(".macro-editor-modal .proj-manag-properties-loading");

    private static final By CONTENT = By.cssSelector(".macro-editor-modal textarea[name='$content']");

    private static final By NO_CONNECTION_HINT = By.cssSelector(".macro-editor-modal .op-filters-no-connection");

    private static final By NOT_AUTHORIZED_MESSAGE =
        By.cssSelector(".macro-editor-modal .op-filters-not-authorized");

    private WYSIWYGEditPage editPage;

    protected AbstractOpenProjectMacroEditModal()
    {
    }

    /**
     * Edit the given page with the WYSIWYG editor, insert the given macro and wait for its edit modal to be displayed.
     *
     * @param setup the test setup.
     * @param docRef the page in which the macro will be inserted.
     * @param macroName the pretty name of the macro, as it is displayed in the macro selector.
     * @param expectedMacroCount the number of macros that are expected to be displayed after filtering the macro
     *     selector by {@code macroName}.
     */
    protected AbstractOpenProjectMacroEditModal(TestUtils setup, DocumentReference docRef, String macroName,
        int expectedMacroCount)
    {
        // Through the edit URL rather than the Edit menu, which has no WYSIWYG entry for the users in simple mode.
        setup.gotoPage(docRef, "edit", "editor=wysiwyg");
        this.editPage = new WYSIWYGEditPage();
        new CKEditor("content").waitToLoad();
        MacroDialogSelectModal selectModal = openMacroSelectModal();
        // CKEditor opens the macro selector, or directly the edit modal of the macro at the caret position.
        By editModal = By.cssSelector(".macro-editor-modal .macro-name");
        By selectorModal = By.cssSelector(".macro-selector-modal");
        setup.getDriver().waitUntilCondition(driver -> isDisplayed(editModal) || isDisplayed(selectorModal));
        if (!isDisplayed(editModal)) {
            selectModal.waitUntilReady();
            selectModal.filterByText(macroName, expectedMacroCount);
            setup.getDriver().findElement(By.cssSelector(".macro-selector-modal .modal-footer .btn-primary")).click();
        }
        waitUntilReady();
    }

    /**
     * @return the WYSIWYG edit page that contains this modal, or {@code null} if the modal was not opened by this page
     *     object.
     */
    public WYSIWYGEditPage getEditPage()
    {
        return this.editPage;
    }

    /**
     * Set the value of a macro parameter.
     *
     * @param name the technical name of the parameter.
     * @param value the value that should be set.
     * @return this object.
     */
    public MacroDialogEditModal setMacroParameter(String name, CharSequence... value)
    {
        selectParameterTab(name);
        WebElement parameterInput = getMacroParameterInput(name);
        parameterInput.clear();
        parameterInput.sendKeys(value);
        return this;
    }

    /**
     * @return the filters of the matching filters way of the field selecting the work items, once they show the query
     *     of the macro
     */
    public FilterBuilderParameter getFilterBuilder()
    {
        WorkItemSourceEditor source = getWorkItemSource();
        // The filters reload their properties when the modal is opened with a connection, or when it's changed.
        getDriver().waitUntilElementDisappears(PROPERTIES_LOADING);
        return source.getFilters();
    }

    /**
     * @return the field choosing how the macro selects its work items (filters, specific work packages, link), in the
     *     tab displaying it
     * @since 1.5.0
     */
    public WorkItemSourceEditor getWorkItemSource()
    {
        selectParameterTab(SOURCE_PARAMETER);
        return new WorkItemSourceEditor();
    }

    /**
     * Replace the macro content as the user would, with the editor of the selected way: the query of the matching
     * filters edited as text (the filters then show it), the ids of the specific work packages pasted, or the link
     * typed.
     *
     * @param content the new macro content, e.g. a query
     * @return this object
     * @since 1.5.0
     */
    public AbstractOpenProjectMacroEditModal setContent(String content)
    {
        closeSuggestDropdowns();
        WorkItemSourceEditor source = getWorkItemSource();
        switch (source.getWay()) {
            case SPECIFIC:
                source.pasteIds(content);
                break;
            case LINK:
                source.setLink(content);
                break;
            case MATCHING_FILTERS:
                source.editQueryAsText(content).editQueryWithFilters();
                break;
            default:
                throw new UnsupportedOperationException("The content of the advanced way can't be set.");
        }
        return this;
    }

    /**
     * @return {@code true} if the modal is open, {@code false} once it's closed, e.g. submitted
     * @since 1.5.0
     */
    public boolean isOpen()
    {
        // The modal loses its "in" class as soon as it starts closing.
        return isDisplayed(By.cssSelector(".macro-editor-modal.in"));
    }

    /**
     * @return the macro content, as it will be submitted (the content field is hidden: the field selecting the work
     *     items edits it)
     * @since 1.5.0
     */
    public String getContent()
    {
        return getDriver().findElementWithoutWaitingWithoutScrolling(CONTENT).getAttribute("value");
    }

    private boolean isDisplayed(By locator)
    {
        return getDriver().findElementsWithoutWaiting(locator).stream().anyMatch(WebElement::isDisplayed);
    }

    protected WebElement getMacroParameterInput(String name)
    {
        return getDriver().findElementWithoutWaitingWithoutScrolling(By.cssSelector(
            String.format("[class*=-editor-modal] .macro-parameter-field input[name='%s'],select[name='%s']", name,
                name)));
    }

    /**
     * @param name the technical name of the parameter.
     * @return {@code true} if the parameter is displayed in the modal, {@code false} if it is hidden or missing.
     * @since 1.3.0-rc-2
     */
    public boolean isMacroParameterDisplayed(String name)
    {
        // The parameters of the tabs that aren't selected are hidden.
        selectParameterTab(name);
        // Look at the whole parameter (its name, description and field), since the input of some fields is hidden and
        // replaced by a widget (e.g. a suggest input).
        return getDriver().findElementsWithoutWaiting(By.cssSelector(
            String.format("[class*=-editor-modal] .macro-parameter[data-id='%s']", name))).stream()
            .anyMatch(WebElement::isDisplayed);
    }

    /**
     * @return {@code true} if the modal displays a filter builder for the filters parameter.
     * @since 1.3.0-rc-2
     */
    public boolean hasFilterBuilder()
    {
        return getDriver()
            .findElementsWithoutWaiting(By.cssSelector(".macro-editor-modal .proj-manag-constraint-builder")).stream()
            .anyMatch(WebElement::isDisplayed);
    }

    /**
     * Display all the parameters: expand every collapsed "More" link of the modal (the one of the parameter list and
     * those of the parameter groups of XWiki 15.10, if the editor still has them) and every collapsed "More options"
     * toggle of the tabs.
     */
    public void clickMore()
    {
        // An open suggest dropdown (e.g. the one of the project) or a notification can cover the links.
        closeSuggestDropdowns();
        getDriver().waitUntilElementDisappears(By.className("xnotification"));
        By collapsedMore = By.xpath("//*[contains(@class, '-editor-modal')]//li[contains(@class, 'more')]"
            + "[.//*[contains(@class, 'arrow-right')]]");
        // Expanding a link can reveal other collapsed ones, inside the parameters it displays.
        for (int i = 0; i < 10; i++) {
            List<WebElement> links = getDriver().findElementsWithoutWaiting(collapsedMore).stream()
                .filter(WebElement::isDisplayed).collect(Collectors.toList());
            if (links.isEmpty()) {
                break;
            }
            links.get(0).click();
        }
        By collapsedOptions = By.cssSelector(".macro-editor-modal .pm-more-options-toggle[aria-expanded='false']");
        for (WebElement toggle : getDriver().findElementsWithoutWaiting(collapsedOptions)) {
            // The toggle is hidden when the parameters under it are all hidden, e.g. by the chosen displayer.
            if (!toggle.findElement(By.xpath("..")).getAttribute(CLASS).contains("pm-hidden")) {
                selectTabOf(toggle);
                getDriver().scrollTo(toggle);
                toggle.click();
                getDriver().waitUntilCondition(driver -> "true".equals(toggle.getAttribute("aria-expanded")));
            }
        }
    }

    /**
     * @param name the technical name of a parameter that is displayed using a selectized input.
     * @return the selectized input of the given parameter name.
     */
    public SuggestInputElement getSuggestInput(String name)
    {
        selectParameterTab(name);
        WebElement input = getMacroParameterInput(name);
        SuggestInputElement suggestInput = new SuggestInputElement(input);
        // The parameters of the modal can be out of view (e.g. above the viewport after scrolling to the footer), and
        // SuggestInputElement#click moves the mouse to its selectize container without scrolling to it.
        getDriver().scrollTo(
            input.findElement(By.xpath("following-sibling::*[contains(@class, 'selectize-control')][1]")));
        return suggestInput;
    }

    /**
     * Select the OpenProject connection that the macro will use.
     *
     * @param connectionId the id of the connection, or an empty string for the default connection
     * @return this object
     */
    public AbstractOpenProjectMacroEditModal selectInstance(String connectionId)
    {
        closeSuggestDropdowns();
        // The instance is in the Connection tab, or on top of the Work Packages tab when the user has to choose it.
        selectParameterTab(INSTANCE_PARAMETER);
        WebElement input = getMacroParameterInput(INSTANCE_PARAMETER);
        getDriver().scrollTo(getParameter(INSTANCE_PARAMETER));
        new Select(input).selectByValue(connectionId);
        // The filters load the properties of the chosen connection, and their values are suggested from it.
        getDriver().waitUntilElementDisappears(PROPERTIES_LOADING);
        return this;
    }

    /**
     * @return {@code true} if the instance is displayed on top of the Work Packages tab, above the field selecting the
     *     work packages, as when the user has to choose the connection (no default connection and several ones)
     * @since 1.5.0
     */
    public boolean isInstanceOnTopOfWorkPackages()
    {
        selectParameterTab(FILTERS_GROUP);
        WebElement instance = getParameter(INSTANCE_PARAMETER);
        WebElement first = getDriver().findElementWithoutWaitingWithoutScrolling(
            By.cssSelector(String.format("#%s%s .macro-parameter", PANE_ID_PREFIX, FILTERS_GROUP)));
        return instance.isDisplayed() && instance.equals(first);
    }

    /**
     * @return {@code true} if the Connection tab is displayed
     * @since 1.5.0
     */
    public boolean isConnectionTabDisplayed()
    {
        return getDriver().findElementsWithoutWaiting(getTabLocator(PANE_ID_PREFIX + "connection")).stream()
            .anyMatch(WebElement::isDisplayed);
    }

    /**
     * Wait for the message telling to choose a connection to get suggestions for the filter values, displayed when the
     * macro has no connection and there is no default one.
     *
     * @return the message
     * @since 1.4.0
     */
    public String getFiltersNoConnectionHint()
    {
        selectParameterTab(FILTERS_GROUP);
        WebElement hint = getDriver().findElementWithoutWaitingWithoutScrolling(NO_CONNECTION_HINT);
        getDriver().waitUntilCondition(driver -> hint.isDisplayed());
        return hint.getText();
    }

    /**
     * Wait for the message telling why the values of the filters can't be suggested, displayed when the current user
     * can't read the data of the connection (e.g. they must connect their OpenProject account).
     *
     * @return the message
     * @since 1.5.0
     */
    public String getFiltersNotAuthorizedMessage()
    {
        return getDriver().findElementWithoutScrolling(NOT_AUTHORIZED_MESSAGE).getText();
    }

    /**
     * @return the URL of the link of the message telling why the values of the filters can't be suggested, to connect
     *     the OpenProject account of the current user
     * @since 1.5.0
     */
    public String getFiltersNotAuthorizedLink()
    {
        return getDriver().findElementWithoutScrolling(NOT_AUTHORIZED_MESSAGE).findElement(By.tagName("a"))
            .getAttribute("href");
    }

    /**
     * @return {@code true} if the message telling to choose a connection to get suggestions for the filter values is
     *     displayed
     * @since 1.4.0
     */
    public boolean isFiltersNoConnectionHintDisplayed()
    {
        selectParameterTab(FILTERS_GROUP);
        return isDisplayed(NO_CONNECTION_HINT);
    }

    /**
     * @return the label of the selected OpenProject connection, e.g. the default connection, once the connection to
     *     preselect is known
     * @since 1.4.0
     */
    public String getSelectedInstance()
    {
        selectParameterTab(INSTANCE_PARAMETER);
        WebElement instance = getMacroParameterInput(INSTANCE_PARAMETER);
        // With several connections, the connection of the link of the page to an OpenProject project is preselected
        // once it's known.
        getDriver().waitUntilCondition(driver -> "true".equals(instance.getAttribute("data-connection-ready")));
        return new Select(instance).getFirstSelectedOption().getText().trim();
    }

    /**
     * Select the tab displaying the given parameter group, or the given parameter, when it's not the selected one. The
     * parameters are grouped in tabs (e.g. Work Packages, Display, Connection), only one of them being visible at a
     * time.
     *
     * @param name the id of a parameter group (e.g. {@code filters}) or the technical name of a parameter
     * @since 1.3.0-rc-15
     */
    public void selectParameterTab(String name)
    {
        List<WebElement> groupTabs = getDriver().findElementsWithoutWaiting(getTabLocator(PANE_ID_PREFIX + name));
        if (!groupTabs.isEmpty()) {
            selectTab(groupTabs.get(0));
        } else {
            getDriver().findElementsWithoutWaiting(By.cssSelector(
                String.format(".macro-editor-modal .macro-parameter[data-id='%s']", name))).stream().findFirst()
                .ifPresent(this::selectTabOf);
        }
    }

    private By getTabLocator(String paneId)
    {
        return By.cssSelector(String.format(".macro-editor-modal a[role='tab'][aria-controls='%s']", paneId));
    }

    private WebElement getParameter(String name)
    {
        return getDriver().findElementWithoutWaitingWithoutScrolling(
            By.cssSelector(String.format(".macro-editor-modal .macro-parameter[data-id='%s']", name)));
    }

    // Selects the tab displaying the given element, if it's in a tab.
    private void selectTabOf(WebElement element)
    {
        List<WebElement> panes =
            element.findElements(By.xpath("ancestor::*[contains(@class, 'macro-parameter-group-members')][1]"));
        if (!panes.isEmpty()) {
            getDriver().findElementsWithoutWaiting(getTabLocator(panes.get(0).getAttribute("id"))).stream()
                .findFirst().ifPresent(this::selectTab);
        }
    }

    private void selectTab(WebElement tab)
    {
        WebElement item = tab.findElement(By.xpath(".."));
        // A hidden tab only holds hidden parameters.
        if (tab.isDisplayed() && !item.getAttribute(CLASS).contains("active")) {
            closeSuggestDropdowns();
            tab.click();
            getDriver().waitUntilCondition(driver -> item.getAttribute(CLASS).contains("active"));
        }
    }

    /**
     * The first suggest input of the modal (e.g. the project) can be focused when the modal is opened, and its
     * dropdown can then cover the other parameters. Close it by clicking outside it.
     */
    private void closeSuggestDropdowns()
    {
        By openDropdown = By.cssSelector(".selectize-dropdown.active");
        if (getDriver().findElementsWithoutWaiting(openDropdown).stream().anyMatch(WebElement::isDisplayed)) {
            getDriver().findElement(By.cssSelector("[class*=-editor-modal] .modal-header")).click();
            getDriver().waitUntilCondition(driver -> getDriver().findElementsWithoutWaiting(openDropdown).stream()
                .noneMatch(WebElement::isDisplayed));
        }
    }

    /**
     * @return the names of the filter presets that can be selected
     * @since 1.3.0-rc-2
     */
    public List<String> getPresetOptions()
    {
        SuggestInputElement presetSuggest = openPresetSuggestions();
        List<String> options = presetSuggest.getSuggestions().stream()
            .map(suggestion -> suggestion.getLabel().trim()).collect(Collectors.toList());
        presetSuggest.hideSuggestions();
        return options;
    }

    /**
     * Select the filter preset that the macro will use.
     *
     * @param presetName the name of the preset
     * @return this object
     * @since 1.3.0-rc-2
     */
    public AbstractOpenProjectMacroEditModal selectPreset(String presetName)
    {
        // The option labels are prefixed, so they can't be matched exactly.
        openPresetSuggestions().getSuggestions().stream()
            .filter(suggestion -> presetName.equals(suggestion.getLabel().trim())).findFirst()
            .orElseThrow(() -> new NoSuchElementException("No filter preset named " + presetName)).select();
        return this;
    }

    private SuggestInputElement openPresetSuggestions()
    {
        selectParameterTab(PRESET_PARAMETER);
        closeSuggestDropdowns();
        // The preset parameter can be at the bottom of the modal, where its dropdown can't open in view.
        WebElement input = getMacroParameterInput(PRESET_PARAMETER);
        getDriver().scrollTo(input.findElement(By.xpath("ancestor::*[contains(@class, 'macro-parameter')][1]")));
        return new SuggestInputElement(input).click().waitForSuggestions();
    }

    /**
     * @return the name of the selected filter preset, or an empty string if no preset is selected
     * @since 1.3.0-rc-2
     */
    public String getSelectedPreset()
    {
        selectParameterTab(PRESET_PARAMETER);
        return getSuggestInput(PRESET_PARAMETER).getSelectedSuggestions().stream().findFirst()
            .map(suggestion -> suggestion.getLabel().trim()).orElse("");
    }

    /**
     * Set a random value for the {@code id} parameter. The Live Data page object needs the macro to have an id.
     *
     * @return this object.
     */
    public AbstractOpenProjectMacroEditModal setRandomId()
    {
        getDriver().executeJavascript("arguments[0].value = arguments[1];", getMacroParameterInput("id"),
            String.valueOf(ThreadLocalRandom.current().nextInt(Integer.MAX_VALUE)));
        return this;
    }

    /**
     * Scroll to the footer of the modal, so that all the parameters are displayed.
     */
    public void scrollToFooter()
    {
        getDriver().scrollTo(getDriver().findElement(By.cssSelector(".macro-editor-modal .modal-footer")));
    }

    @Override
    public void clickSubmit()
    {
        // A notification triggered by a previous save may still be displayed on top of the modal footer.
        getDriver().waitUntilElementDisappears(By.className("xnotification"));
        // Submitting the modal makes CKEditor refresh the edited content (render the macros again), replacing the
        // edited document. The macro widgets are initialized at the end of the refresh, and saving before that would
        // save their output instead of the macro calls, so we wait for the new document and for its widgets to be
        // initialized (their wrapper is created before, and gets the widget id when the widget is initialized).
        CKEditor editor = new CKEditor("content");
        WebElement[] editedBody = new WebElement[1];
        editor.executeOnIframe(() -> editedBody[0] = getDriver().findElement(By.tagName("body")));
        getDriver().findElement(By.cssSelector(".macro-editor-modal .modal-footer .btn-primary")).click();
        editor.executeOnIframe(() -> {
            getDriver().waitUntilCondition(ExpectedConditions.stalenessOf(editedBody[0]));
            getDriver().waitUntilCondition(driver -> {
                List<WebElement> wrappers = getDriver().findElementsWithoutWaiting(By.cssSelector(WIDGET_WRAPPER));
                return !wrappers.isEmpty()
                    && wrappers.stream().allMatch(wrapper -> wrapper.getAttribute("data-cke-widget-id") != null);
            });
        });
    }

    /**
     * Close this modal without applying its changes.
     *
     * @since 1.5.0
     */
    public void cancel()
    {
        closeSuggestDropdowns();
        getDriver().findElement(By.cssSelector(".macro-editor-modal .modal-header .close")).click();
        getDriver().waitUntilElementDisappears(By.cssSelector(".macro-editor-modal"));
    }

    /**
     * Close this modal without applying its changes, then open the edit modal of the same macro again, in the same
     * editor.
     *
     * @return this object, modelling the modal opened again
     * @since 1.4.0
     */
    public AbstractOpenProjectMacroEditModal cancelAndEditAgain()
    {
        cancel();
        // The edited macro stays selected in the editor, so inserting a macro opens its edit modal.
        openMacroSelectModal();
        waitUntilReady();
        return this;
    }

    private MacroDialogSelectModal openMacroSelectModal()
    {
        getDriver().findElement(By.xpath("//a[contains(@class, 'cke_button') and contains(@title, 'Insert')]"))
            .click();
        getDriver().waitUntilElementIsVisible(By.className("cke_panel_frame"));
        WebElement panelIframe = getDriver().findElement(By.className("cke_panel_frame"));
        getDriver().switchTo().frame(panelIframe);
        getDriver()
            .findElement(By.xpath("//span[@class='cke_menubutton_label' and contains(text(), 'Other Macros')]"))
            .click();
        getDriver().switchTo().defaultContent();
        return new MacroDialogSelectModal();
    }
}
