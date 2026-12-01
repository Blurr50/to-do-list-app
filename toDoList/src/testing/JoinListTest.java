package testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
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
import javax.swing.text.AbstractDocument;
import javax.swing.text.BadLocationException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import app.AppFrame;
import database.UserDAO;
import database.UserDAO.RegisterResult;
import model.User;

class JoinListTest {

	private final User alice = new User(1, "alice", 10, "ABC234");

	// What the mocked UserDAO returns
	private RegisterResult registerResult = RegisterResult.OK;
	private User loginResult = alice;

	private MockedConstruction<UserDAO> userDaoCtor;
	private MockedStatic<JOptionPane> pane;

	private AppFrame frame;
	private pages.JoinList page;

	@BeforeEach
	void setUp() {
		userDaoCtor = mockConstruction(UserDAO.class, (dao, ctx) -> {
			when(dao.registerAndJoin(any(), any(), any())).thenAnswer(inv -> registerResult);
			when(dao.login(any(), any())).thenAnswer(inv -> loginResult);
		});
		pane = mockStatic(JOptionPane.class);

		frame = mock(AppFrame.class); // constructors don't run, so no display is needed
		page = new pages.JoinList(frame);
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
			Field f = pages.JoinList.class.getDeclaredField(name);
			f.setAccessible(true);
			return (T) f.get(page);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Could not read field " + name, e);
		}
	}

	private JTextField box(int n) {
		return field("txtCode" + n);
	}

	private JTextField username() {
		return field("txtUsername");
	}

	private JPasswordField password() {
		return field("txtPassword");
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

	/** Types one character per box, the way a user would. */
	private void enterCode(String code) {
		for (int i = 0; i < code.length(); i++) {
			box(i + 1).setText(String.valueOf(code.charAt(i)));
		}
	}

	private String codeInBoxes() {
		StringBuilder sb = new StringBuilder();
		for (int i = 1; i <= 6; i++) {
			sb.append(box(i).getText());
		}
		return sb.toString();
	}

	private void fillAccount(String user, String pass) {
		username().setText(user);
		password().setText(pass);
	}

	private void clickJoin() {
		fire(buttonContaining("Join list"));
	}

	/** Runs the button's listeners directly. */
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

	private static void pressBackspace(JTextField target) {
		KeyEvent e = new KeyEvent(target, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, KeyEvent.VK_BACK_SPACE,
				KeyEvent.CHAR_UNDEFINED);
		for (KeyListener l : target.getKeyListeners()) {
			l.keyPressed(e);
		}
	}

	private UserDAO dao() {
		return userDaoCtor.constructed().get(0);
	}

	// =====================================================================
	// construction
	// =====================================================================

	@Nested
	class Construction {

		@Test
		void setsFrameTitle() {
			verify(frame).setTitle("To-Dodo List - Join");
		}

		@Test
		void allFieldsStartEmpty() {
			assertEquals("", codeInBoxes());
			assertEquals("", username().getText());
			assertEquals(0, password().getPassword().length);
		}

		@Test
		void doesNotTouchTheDatabaseUntilJoining() {
			assertTrue(userDaoCtor.constructed().isEmpty());
		}
	}

	// =====================================================================
	// invite code boxes: typing behaviour
	// =====================================================================

	@Nested
	class CodeBoxes {

		@Test
		void lowercaseLettersBecomeUppercase() {
			box(1).setText("a");

			assertEquals("A", box(1).getText());
		}

		@Test
		void digitsAreAccepted() {
			box(1).setText("7");

			assertEquals("7", box(1).getText());
		}

		@Test
		void boxKeepsOnlyTheLastCharacterTyped() {
			box(1).setText("abc");

			assertEquals("C", box(1).getText());
		}

		@Test
		void typingOverAnExistingCharacterReplacesIt() {
			box(1).setText("a");
			box(1).setText("z");

			assertEquals("Z", box(1).getText());
		}

		@ParameterizedTest
		@CsvSource({ "'-'", "'!'", "' '" })
		void symbolsAndSpacesAreIgnored(String typed) {
			box(1).setText(typed);

			assertEquals("", box(1).getText());
		}

		@Test
		void symbolDoesNotReplaceAnExistingCharacter() {
			box(1).setText("a");
			box(1).setText("-");

			assertEquals("A", box(1).getText());
		}

		@Test
		void boxCanBeCleared() {
			box(1).setText("a");

			box(1).setText("");

			assertEquals("", box(1).getText());
		}

		@Test
		void insertStringIsFilteredToo() throws BadLocationException {
			((AbstractDocument) box(2).getDocument()).insertString(0, "q", null);

			assertEquals("Q", box(2).getText());
		}

		@Test
		void everyBoxAppliesTheSameRules() {
			for (int i = 1; i <= 6; i++) {
				box(i).setText("x");
				assertEquals("X", box(i).getText(), "box " + i);
			}
		}

		@Test
		void backspaceInEmptyBoxClearsThePreviousBox() {
			box(1).setText("a");

			pressBackspace(box(2));

			assertEquals("", box(1).getText());
		}

		@Test
		void backspaceInFilledBoxLeavesThePreviousBoxAlone() {
			box(1).setText("a");
			box(2).setText("b");

			pressBackspace(box(2));

			assertEquals("A", box(1).getText());
		}

		@Test
		void backspaceInFirstBoxDoesNothingAndDoesNotFail() {
			pressBackspace(box(1));

			assertEquals("", box(1).getText());
		}

		@Test
		void otherKeysDoNotClearThePreviousBox() {
			box(1).setText("a");
			KeyEvent e = new KeyEvent(box(2), KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, KeyEvent.VK_A, 'a');

			for (KeyListener l : box(2).getKeyListeners()) {
				l.keyPressed(e);
			}

			assertEquals("A", box(1).getText());
		}
	}

	// =====================================================================
	// validation
	// =====================================================================

	@Nested
	class Validation {

		@Test
		void emptyCodeAsksForAllSixCharacters() {
			fillAccount("alice", "secret1");

			clickJoin();

			pane.verify(() -> JOptionPane.showMessageDialog(page, "Please enter all 6 characters."));
			assertTrue(userDaoCtor.constructed().isEmpty(), "must not touch the database");
			verify(frame, never()).logIn(any());
		}

		@Test
		void partialCodeAsksForAllSixCharacters() {
			enterCode("ABC");
			fillAccount("alice", "secret1");

			clickJoin();

			pane.verify(() -> JOptionPane.showMessageDialog(page, "Please enter all 6 characters."));
			assertTrue(userDaoCtor.constructed().isEmpty());
		}

		@Test
		void codeProblemIsReportedBeforeAccountProblem() {
			enterCode("ABC");
			fillAccount("a", "1");

			clickJoin();

			pane.verify(() -> JOptionPane.showMessageDialog(page, "Please enter all 6 characters."));
			pane.verify(() -> JOptionPane.showMessageDialog(page, "Username must be at least 3 characters long."),
					never());
		}

		@ParameterizedTest
		@CsvSource({ "ab,      secret1, Username must be at least 3 characters long.",
				"'a b c', secret1, Username can't contain spaces.",
				"alice,   12345,   Password must be at least 6 characters long." })
		void invalidAccountShowsMessageAndDoesNothingElse(String user, String pass, String message) {
			enterCode("ABC234");
			fillAccount(user, pass);

			clickJoin();

			pane.verify(() -> JOptionPane.showMessageDialog(page, message));
			assertTrue(userDaoCtor.constructed().isEmpty(), "must not touch the database");
			verify(frame, never()).logIn(any());
		}

		@Test
		void invalidInputKeepsWhatWasTyped() {
			enterCode("ABC234");
			fillAccount("ab", "secret1");

			clickJoin();

			assertEquals("ABC234", codeInBoxes());
			assertEquals("ab", username().getText());
			assertEquals("secret1", String.valueOf(password().getPassword()));
		}
	}

	// =====================================================================
	// joining
	// =====================================================================

	@Nested
	class Joining {

		@BeforeEach
		void fillValidForm() {
			enterCode("abc234");
			fillAccount("alice", "secret1");
		}

		@Test
		void successRegistersWithUppercaseCodeLogsInAndShowsList() {
			clickJoin();

			verify(dao()).registerAndJoin("alice", "secret1", "ABC234");
			verify(dao()).login("alice", "secret1");
			verify(frame).logIn(alice);
			pane.verifyNoInteractions();
		}

		@Test
		void successClearsEveryField() {
			clickJoin();

			assertEquals("", codeInBoxes());
			assertEquals("", username().getText());
			assertEquals(0, password().getPassword().length);
		}

		@Test
		void usernameIsTrimmedButPasswordIsNot() {
			fillAccount("  alice  ", " secret1 ");

			clickJoin();

			verify(dao()).registerAndJoin("alice", " secret1 ", "ABC234");
		}

		@Test
		void pressingEnterInPasswordFieldJoins() {
			password().postActionEvent();

			verify(frame).logIn(alice);
		}

		@Test
		void unknownCodeShowsMessageWithTheCode() {
			registerResult = RegisterResult.NO_SUCH_TEAM;

			clickJoin();

			pane.verify(() -> JOptionPane.showMessageDialog(page,
					"No team uses the invite code ABC234. Check the code and try again."));
			verify(dao(), never()).login(any(), any());
			verify(frame, never()).logIn(any());
		}

		@Test
		void unknownCodeKeepsFieldsSoUserCanFixThem() {
			registerResult = RegisterResult.NO_SUCH_TEAM;

			clickJoin();

			assertEquals("ABC234", codeInBoxes());
			assertEquals("alice", username().getText());
		}

		@Test
		void usernameTakenShowsMessageAndStaysOnPage() {
			registerResult = RegisterResult.USERNAME_TAKEN;

			clickJoin();

			pane.verify(() -> JOptionPane.showMessageDialog(page, "That username is already taken."));
			verify(dao(), never()).login(any(), any());
			verify(frame, never()).logIn(any());
			assertEquals("alice", username().getText());
			assertEquals("ABC234", codeInBoxes());
		}

		@Test
		void codeTakenResultFallsThroughToLogin() {
			// Characterization: registerAndJoin never returns CODE_TAKEN, and only
			// NO_SUCH_TEAM and USERNAME_TAKEN stop the flow.
			registerResult = RegisterResult.CODE_TAKEN;

			clickJoin();

			verify(frame).logIn(alice);
		}
	}

	// =====================================================================
	// other buttons and links
	// =====================================================================

	@Nested
	class Navigation {

		@Test
		void generateInviteCodeOpensInviteReadyPage() {
			fire(buttonContaining("Generate invite code"));

			verify(frame).openInviteReady();
		}

		@Test
		void generateInviteCodeDoesNotTouchTheDatabaseOrFields() {
			enterCode("ABC234");

			fire(buttonContaining("Generate invite code"));

			assertTrue(userDaoCtor.constructed().isEmpty());
			assertEquals("ABC234", codeInBoxes());
		}

		@Test
		void alreadAMemberLinkOpensLoginPage() {
			click(labelContaining("Already a member?"));

			verify(frame).showPage(AppFrame.LOGIN);
		}

		@Test
		void alreadyAMemberLinkDoesNotJoinAnything() {
			click(labelContaining("Already a member?"));

			assertTrue(userDaoCtor.constructed().isEmpty());
			verify(frame, never()).logIn(any());
		}
	}
}
