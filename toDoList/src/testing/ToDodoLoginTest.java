package testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.image.BufferedImage;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JButton;
import javax.swing.JCheckBox;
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
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import app.AppFrame;
import database.UserDAO;
import model.User;
import pages.ToDodoLogin;

/**
 * Lives in the "testing" package. ToDodoLogin's nested placeholder fields are
 * package-private, so they are created through reflection.
 */
class ToDodoLoginTest {

	private final User alice = new User(1, "alice", 10, "TEAM01");

	// What the mocked UserDAO returns
	private User loginResult = alice;

	private MockedConstruction<UserDAO> userDaoCtor;
	private MockedStatic<JOptionPane> pane;

	private AppFrame frame;
	private ToDodoLogin page;

	@BeforeEach
	void setUp() {
		userDaoCtor = mockConstruction(UserDAO.class,
				(dao, ctx) -> when(dao.login(any(), any())).thenAnswer(inv -> loginResult));
		pane = mockStatic(JOptionPane.class);

		frame = mock(AppFrame.class); // constructors don't run, so no display is needed
		page = new ToDodoLogin(frame);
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
			Field f = ToDodoLogin.class.getDeclaredField(name);
			f.setAccessible(true);
			return (T) f.get(page);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Could not read field " + name, e);
		}
	}

	private JTextField username() {
		return field("txtEmail");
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

	private JLabel labelWithText(String text) {
		return all(page, JLabel.class).stream().filter(l -> text.equals(l.getText())).findFirst()
				.orElseThrow(() -> new AssertionError("No label: " + text));
	}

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

	private void fill(String user, String pass) {
		username().setText(user);
		password().setText(pass);
	}

	private void clickSignIn() {
		fire(buttonContaining("Sign in"));
	}

	private UserDAO dao() {
		return userDaoCtor.constructed().get(0);
	}

	private static Object create(String simpleName, String hint) {
		try {
			for (Class<?> c : ToDodoLogin.class.getDeclaredClasses()) {
				if (c.getSimpleName().equals(simpleName)) {
					Constructor<?> ctor = c.getDeclaredConstructor(String.class);
					ctor.setAccessible(true);
					return ctor.newInstance(hint);
				}
			}
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Could not create " + simpleName, e);
		}
		throw new AssertionError("No nested class " + simpleName);
	}

	// =====================================================================
	// construction
	// =====================================================================

	@Nested
	class Construction {

		@Test
		void setsFrameTitle() {
			verify(frame).setTitle("To-Dodo List - Login");
		}

		@Test
		void fieldsStartEmpty() {
			assertEquals("", username().getText());
			assertEquals(0, password().getPassword().length);
		}

		@Test
		void passwordIsHiddenByDefault() {
			assertTrue(password().getEchoChar() != 0);
		}

		@Test
		void rememberMeIsTickedByDefault() {
			JCheckBox remember = all(page, JCheckBox.class).get(0);

			assertEquals("Remember me", remember.getText());
			assertTrue(remember.isSelected());
		}

		@Test
		void doesNotTouchTheDatabaseUntilSigningIn() {
			assertTrue(userDaoCtor.constructed().isEmpty());
		}
	}

	// =====================================================================
	// validation
	// =====================================================================

	@Nested
	class Validation {

		@ParameterizedTest
		@CsvSource({ "'',      ''", "alice,   ''", "'',      secret1", "'   ',   secret1" })
		void missingUsernameOrPasswordShowsMessageAndSkipsDatabase(String user, String pass) {
			fill(user, pass);

			clickSignIn();

			pane.verify(() -> JOptionPane.showMessageDialog(page, "Enter your username and password."));
			assertTrue(userDaoCtor.constructed().isEmpty(), "must not touch the database");
			verify(frame, never()).logIn(any());
		}

		@Test
		void missingInputKeepsWhatWasTyped() {
			fill("alice", "");

			clickSignIn();

			assertEquals("alice", username().getText());
		}
	}

	// =====================================================================
	// signing in
	// =====================================================================

	@Nested
	class SigningIn {

		@Test
		void successLogsInWithTheUser() {
			fill("alice", "secret1");

			clickSignIn();

			verify(dao()).login("alice", "secret1");
			verify(frame).logIn(alice);
			pane.verifyNoInteractions();
		}

		@Test
		void successClearsPasswordButKeepsUsername() {
			fill("alice", "secret1");

			clickSignIn();

			assertEquals(0, password().getPassword().length);
			assertEquals("alice", username().getText());
		}

		@Test
		void usernameIsTrimmedButPasswordIsNot() {
			fill("  alice  ", " secret1 ");

			clickSignIn();

			verify(dao()).login("alice", " secret1 ");
		}

		@Test
		void pressingEnterInPasswordFieldSignsIn() {
			fill("alice", "secret1");

			password().postActionEvent();

			verify(frame).logIn(alice);
		}

		@Test
		void wrongCredentialsShowMessageAndStayOnPage() {
			loginResult = null;
			fill("alice", "wrong");

			clickSignIn();

			pane.verify(() -> JOptionPane.showMessageDialog(page, "Invalid username or password"));
			verify(frame, never()).logIn(any());
		}

		@Test
		void wrongCredentialsKeepTheTypedValues() {
			loginResult = null;
			fill("alice", "wrong");

			clickSignIn();

			assertEquals("alice", username().getText());
			assertEquals("wrong", String.valueOf(password().getPassword()));
		}
	}

	// =====================================================================
	// other controls
	// =====================================================================

	@Nested
	class OtherControls {

		@Test
		void createAccountButtonOpensJoinPage() {
			fire(buttonContaining("Create a free account"));

			verify(frame).showPage(AppFrame.CREATE_ACCOUNT);
			assertTrue(userDaoCtor.constructed().isEmpty());
		}

		@Test
		void eyeIconTogglesPasswordVisibility() {
			JLabel eye = labelWithText("\uD83D\uDC41");
			char hidden = password().getEchoChar();

			click(eye);
			assertEquals(0, password().getEchoChar(), "password should now be visible");

			click(eye);
			assertEquals('\u2022', password().getEchoChar(), "password should be hidden again");
			assertFalse(hidden == 0);
		}

		@Test
		void eyeIconDoesNotChangeTheTypedPassword() {
			password().setText("secret1");

			click(labelWithText("\uD83D\uDC41"));

			assertEquals("secret1", String.valueOf(password().getPassword()));
		}
	}

	// =====================================================================
	// placeholder fields (created through reflection)
	// =====================================================================

	@Nested
	class PlaceholderFields {

		@Test
		void textFieldPaintsWithAndWithoutTextWithoutErrors() {
			JTextField field = (JTextField) create("PlaceholderTextField", "hint");
			field.setSize(200, 30);
			BufferedImage img = new BufferedImage(200, 30, BufferedImage.TYPE_INT_ARGB);

			field.paint(img.getGraphics());
			field.setText("typed");
			field.paint(img.getGraphics());
		}

		@Test
		void passwordFieldPaintsWithAndWithoutTextWithoutErrors() {
			JPasswordField field = (JPasswordField) create("PlaceholderPasswordField", "hint");
			field.setSize(200, 30);
			BufferedImage img = new BufferedImage(200, 30, BufferedImage.TYPE_INT_ARGB);

			field.paint(img.getGraphics());
			field.setText("typed");
			field.paint(img.getGraphics());
		}
	}
}