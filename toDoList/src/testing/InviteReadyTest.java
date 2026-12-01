package testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Component;
import java.awt.Container;
import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPasswordField;
import javax.swing.JTextField;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import app.AppFrame;
import database.UserDAO;
import database.UserDAO.RegisterResult;
import model.User;

class InviteReadyTest {

	private final User alice = new User(1, "alice", 10, "67DODO");

	// What the mocked UserDAO returns
	private RegisterResult registerResult = RegisterResult.OK;
	private User loginResult = alice;

	private MockedConstruction<UserDAO> userDaoCtor;
	private MockedStatic<JOptionPane> pane;

	private AppFrame frame;
	private pages.InviteReady page;

	@BeforeEach
	void setUp() {
		userDaoCtor = mockConstruction(UserDAO.class, (dao, ctx) -> {
			when(dao.registerNewTeam(any(), any(), any())).thenAnswer(inv -> registerResult);
			when(dao.login(any(), any())).thenAnswer(inv -> loginResult);
			when(dao.generateInviteCode()).thenReturn("NEWCODE");
		});
		pane = mockStatic(JOptionPane.class);

		frame = mock(AppFrame.class); // constructors don't run, so no display is needed
		page = new pages.InviteReady(frame);
	}

	@AfterEach
	void tearDown() {
		pane.close();
		userDaoCtor.close();
	}

	// =====================================================================
	// helpers
	// =====================================================================

	@SuppressWarnings("unchecked")
	private <T> T field(String name) {
		try {
			Field f = pages.InviteReady.class.getDeclaredField(name);
			f.setAccessible(true);
			return (T) f.get(page);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Could not read field " + name, e);
		}
	}

	private JTextField username() {
		return field("txtUsername");
	}

	private JPasswordField password() {
		return field("txtPassword");
	}

	private JLabel codeLabel() {
		return field("lblInviteCode");
	}

	private static <T extends Component> List<T> all(Container root, Class<T> type) {
		List<T> found = new ArrayList<>();
		for (Component c : root.getComponents()) {
			if (type.isInstance(c)) {
				found.add(type.cast(c));
			}
			if (c instanceof Container child) {
				found.addAll(all(child, type));
			}
		}
		return found;
	}

	private JButton buttonContaining(String text) {
		return all(page, JButton.class).stream().filter(b -> b.getText() != null && b.getText().contains(text))
				.findFirst().orElseThrow(() -> new AssertionError("No button containing: " + text));
	}

	private JLabel labelContaining(String text) {
		return all(page, JLabel.class).stream().filter(l -> l.getText() != null && l.getText().contains(text))
				.findFirst().orElseThrow(() -> new AssertionError("No label containing: " + text));
	}

	private void fill(String user, String pass) {
		username().setText(user);
		password().setText(pass);
	}

	private void clickGo() {
		buttonContaining("Go to team to-do list").doClick(0);
	}

	/**
	 * Runs the button's listeners directly (avoids doClick's Toolkit.sync call).
	 */
	private static void fire(JButton b) {
		for (ActionListener l : b.getActionListeners()) {
			l.actionPerformed(null);
		}
	}

	private static void click(Component c) {
		MouseEvent e = new MouseEvent(c, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 5, 5, 1, false);
		for (MouseListener l : c.getMouseListeners()) {
			l.mouseClicked(e);
		}
	}

	private UserDAO dao() {
		return userDaoCtor.constructed().get(0);
	}

	// =====================================================================
	// construction and setInviteCode
	// =====================================================================

	@Nested
	class Construction {

		@Test
		void setsFrameTitle() {
			verify(frame).setTitle("To-Dodo List - Invite ready");
		}

		@Test
		void showsPlaceholderCodeAndEmptyFields() {
			assertEquals("67DODO", codeLabel().getText());
			assertEquals("", username().getText());
			assertEquals(0, password().getPassword().length);
		}

		@Test
		void doesNotTouchTheDatabaseUntilContinuing() {
			assertTrue(userDaoCtor.constructed().isEmpty());
		}

		@Test
		void setInviteCodeUpdatesLabel() {
			page.setInviteCode("ABC234");

			assertEquals("ABC234", codeLabel().getText());
		}

		@Test
		void setInviteCodeIsUsedWhenCreatingTheTeam() {
			page.setInviteCode("ABC234");
			fill("alice", "secret1");

			clickGo();

			verify(dao()).registerNewTeam("alice", "secret1", "ABC234");
		}
	}

	// =====================================================================
	// validation
	// =====================================================================

	@Nested
	class Validation {

		@ParameterizedTest
		@CsvSource({ "ab,      secret1, Username must be at least 3 characters long.",
				"'a b c', secret1, Username can't contain spaces.",
				"alice,   12345,   Password must be at least 6 characters long." })
		void invalidInputShowsMessageAndDoesNothingElse(String user, String pass, String message) {
			fill(user, pass);

			clickGo();

			pane.verify(() -> JOptionPane.showMessageDialog(page, message));
			assertTrue(userDaoCtor.constructed().isEmpty(), "must not touch the database");
			verify(frame, never()).logIn(any());
		}

		@Test
		void invalidInputKeepsWhatWasTyped() {
			fill("ab", "secret1");

			clickGo();

			assertEquals("ab", username().getText());
			assertEquals("secret1", String.valueOf(password().getPassword()));
		}

		@Test
		void surroundingSpacesInUsernameAreTrimmedBeforeChecking() {
			fill("  alice  ", "secret1");

			clickGo();

			verify(dao()).registerNewTeam("alice", "secret1", "67DODO");
		}

		@Test
		void passwordIsNotTrimmed() {
			fill("alice", " secret1 ");

			clickGo();

			verify(dao()).registerNewTeam("alice", " secret1 ", "67DODO");
		}
	}

	// =====================================================================
	// creating the team
	// =====================================================================

	@Nested
	class Creating {

		@Test
		void successLogsInAndClearsFields() {
			fill("alice", "secret1");

			clickGo();

			verify(dao()).registerNewTeam("alice", "secret1", "67DODO");
			verify(dao()).login("alice", "secret1");
			verify(frame).logIn(alice);
			assertEquals("", username().getText());
			assertEquals(0, password().getPassword().length);
			pane.verifyNoInteractions();
		}

		@Test
		void pressingEnterInPasswordFieldContinues() {
			fill("alice", "secret1");

			password().postActionEvent();

			verify(frame).logIn(alice);
		}

		@Test
		void usernameTakenShowsMessageAndStaysOnPage() {
			registerResult = RegisterResult.USERNAME_TAKEN;
			fill("alice", "secret1");

			clickGo();

			pane.verify(() -> JOptionPane.showMessageDialog(page, "That username is already taken."));
			verify(dao(), never()).login(any(), any());
			verify(frame, never()).logIn(any());
			assertEquals("alice", username().getText(), "fields should be kept so the user can edit");
		}

		@Test
		void codeTakenGeneratesFreshCodeAndAsksToClickAgain() {
			registerResult = RegisterResult.CODE_TAKEN;
			fill("alice", "secret1");

			clickGo();

			assertEquals("NEWCODE", codeLabel().getText());
			pane.verify(() -> JOptionPane.showMessageDialog(page,
					"That invite code was just taken, so we made you a new one. Click again to continue."));
			verify(dao(), never()).login(any(), any());
			verify(frame, never()).logIn(any());
			assertEquals("alice", username().getText());
		}

		@Test
		void clickingAgainAfterCodeTakenUsesTheNewCode() {
			registerResult = RegisterResult.CODE_TAKEN;
			fill("alice", "secret1");
			clickGo();

			registerResult = RegisterResult.OK;
			clickGo();

			ArgumentCaptor<String> codes = ArgumentCaptor.forClass(String.class);
			// two DAOs were created (one per click); check the second one saw the new code
			assertEquals(2, userDaoCtor.constructed().size());
			verify(userDaoCtor.constructed().get(1)).registerNewTeam(any(), any(), codes.capture());
			assertEquals("NEWCODE", codes.getValue());
			verify(frame).logIn(alice);
		}

		@Test
		void noSuchTeamResultIsNotTreatedAsAnErrorHere() {
			// Characterization: only USERNAME_TAKEN and CODE_TAKEN stop the flow.
			// registerNewTeam never returns NO_SUCH_TEAM, so this just documents the
			// fall-through.
			registerResult = RegisterResult.NO_SUCH_TEAM;
			fill("alice", "secret1");

			clickGo();

			verify(frame).logIn(alice);
		}
	}

	// =====================================================================
	// back link
	// =====================================================================

	@Nested
	class Navigation {

		@Test
		void backLinkOpensJoinPage() {
			click(labelContaining("Back to join a list"));

			verify(frame).showPage(AppFrame.CREATE_ACCOUNT);
		}

		@Test
		void backLinkDoesNotCreateAnything() {
			click(labelContaining("Back to join a list"));

			assertTrue(userDaoCtor.constructed().isEmpty());
			verify(frame, never()).logIn(any());
		}
	}

	// =====================================================================
	// copy button
	// =====================================================================

	@Nested
	class CopyCode {

		private Clipboard clipboard;
		private MockedStatic<Toolkit> toolkitStatic;

		@BeforeEach
		void fakeClipboard() {
			clipboard = mock(Clipboard.class);
			Toolkit toolkit = mock(Toolkit.class);
			when(toolkit.getSystemClipboard()).thenReturn(clipboard);
			toolkitStatic = mockStatic(Toolkit.class);
			toolkitStatic.when(Toolkit::getDefaultToolkit).thenReturn(toolkit);
		}

		@AfterEach
		void restoreToolkit() {
			toolkitStatic.close();
		}

		@Test
		void copiesTheCurrentCodeToTheClipboard() throws Exception {
			page.setInviteCode("ABC234");

			fire(buttonContaining("Copy code"));

			ArgumentCaptor<StringSelection> captor = ArgumentCaptor.forClass(StringSelection.class);
			verify(clipboard).setContents(captor.capture(), any());
			assertEquals("ABC234", captor.getValue().getTransferData(DataFlavor.stringFlavor));
		}

		@Test
		void buttonBrieflyShowsCopiedThenRestoresItsText() throws Exception {
			JButton copy = buttonContaining("Copy code");
			String original = copy.getText();

			fire(copy);

			assertEquals("Copied!", copy.getText());

			// the Swing timer restores the text after about 1.2 seconds
			long deadline = System.currentTimeMillis() + 5000;
			while (!original.equals(copy.getText()) && System.currentTimeMillis() < deadline) {
				Thread.sleep(50);
			}
			assertEquals(original, copy.getText());
		}

		@Test
		void copyReflectsCodeChangedAfterConstruction() throws Exception {
			JButton copy = buttonContaining("Copy code"); // look up once: its text changes to "Copied!" after a click

			fire(copy);
			page.setInviteCode("ZZZ999");
			fire(copy);

			ArgumentCaptor<StringSelection> captor = ArgumentCaptor.forClass(StringSelection.class);
			verify(clipboard, org.mockito.Mockito.times(2)).setContents(captor.capture(), any());
			assertEquals("ZZZ999", captor.getValue().getTransferData(DataFlavor.stringFlavor));
		}
	}
}