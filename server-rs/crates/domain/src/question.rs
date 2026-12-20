//! Questions organizers ask when people sign up.

use std::ops::RangeInclusive;

use crate::{Error, Result, text};

pub(crate) const MAX_QUESTIONS: usize = 20;
pub(crate) const MAX_OPTIONS: usize = 20;
const MAX_PROMPT_LENGTH: usize = 200;
const MAX_OPTION_LENGTH: usize = 100;
const MAX_TEXT_ANSWER_LENGTH: usize = 1000;
const MAX_SCRAMBLED_ANSWER_LENGTH: usize = 100;
pub(crate) const SCALE: RangeInclusive<u8> = 1..=5;

/// A question's ID, given by the database.
#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Hash)]
pub struct QuestionId(pub i64);

/// What kind of answer a question takes.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum QuestionKind {
    /// Free text.
    Text,
    /// Exactly one of the options.
    SingleChoice(Vec<String>),
    /// One or more of the options.
    MultipleChoice(Vec<String>),
    /// A whole number on [`SCALE`].
    Scale,
    /// Free text that the web app lets people build one letter at a time from dropdowns, for fun.
    Scrambled,
}

impl QuestionKind {
    /// The options of a choice question, empty for the others.
    #[must_use]
    pub fn options(&self) -> &[String] {
        match self {
            Self::SingleChoice(options) | Self::MultipleChoice(options) => options,
            Self::Text | Self::Scale | Self::Scrambled => &[],
        }
    }
}

/// A question as an organizer writes it, before it is checked.
#[derive(Debug, Clone)]
pub struct QuestionDraft {
    pub prompt: String,
    pub kind: QuestionKind,
    pub required: bool,
}

/// A question everyone who signs up answers. The event keeps them in the order they are shown.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Question {
    /// `None` until it is saved.
    pub id: Option<QuestionId>,
    pub prompt: String,
    pub kind: QuestionKind,
    pub required: bool,
}

impl Question {
    /// Checks the draft: a prompt of at most 200 characters, and for choice questions 2 to 20
    /// different options of at most 100 characters each.
    pub(crate) fn new(draft: QuestionDraft) -> Result<Self> {
        let kind = match draft.kind {
            QuestionKind::SingleChoice(options) => {
                QuestionKind::SingleChoice(valid_options(&options)?)
            }
            QuestionKind::MultipleChoice(options) => {
                QuestionKind::MultipleChoice(valid_options(&options)?)
            }
            other => other,
        };
        Ok(Self {
            id: None,
            prompt: text::required_up_to(&draft.prompt, "Question", MAX_PROMPT_LENGTH)?,
            kind,
            required: draft.required,
        })
    }

    /// Whether the other question asks the same thing in the same way, ignoring IDs.
    pub(crate) fn same_as(&self, other: &Self) -> bool {
        self.prompt == other.prompt && self.kind == other.kind && self.required == other.required
    }

    /// Checks an answer, given as the chosen values without surrounding whitespace, and returns
    /// the values to store: a choice question's in the order of its options. An empty answer is
    /// fine unless the question is required.
    pub(crate) fn check(&self, mut values: Vec<String>) -> Result<Vec<String>> {
        let prompt = || self.prompt.clone();
        if values.is_empty() {
            return if self.required {
                Err(Error::AnswerRequired(prompt()))
            } else {
                Ok(values)
            };
        }
        if values.iter().any(String::is_empty) {
            return Err(Error::AnswerBlank(prompt()));
        }
        let single = |values: &[String]| {
            if values.len() == 1 {
                Ok(())
            } else {
                Err(Error::OneAnswer(prompt()))
            }
        };
        let within = |values: &[String], max: usize| {
            if values[0].chars().count() > max {
                Err(Error::AnswerTooLong(prompt()))
            } else {
                Ok(())
            }
        };
        match &self.kind {
            QuestionKind::Text => {
                single(&values)?;
                within(&values, MAX_TEXT_ANSWER_LENGTH)?;
            }
            QuestionKind::Scrambled => {
                single(&values)?;
                within(&values, MAX_SCRAMBLED_ANSWER_LENGTH)?;
            }
            QuestionKind::Scale => {
                single(&values)?;
                if !values[0].parse().is_ok_and(|n: u8| SCALE.contains(&n)) {
                    return Err(Error::NotOnScale(prompt()));
                }
            }
            QuestionKind::SingleChoice(options) => {
                single(&values)?;
                self.require_options(&values, options)?;
            }
            QuestionKind::MultipleChoice(options) => {
                let mut distinct = values.clone();
                distinct.sort();
                distinct.dedup();
                if distinct.len() != values.len() {
                    return Err(Error::OptionChosenTwice(prompt()));
                }
                self.require_options(&values, options)?;
                values.sort_by_key(|value| options.iter().position(|option| option == value));
            }
        }
        Ok(values)
    }

    fn require_options(&self, values: &[String], options: &[String]) -> Result<()> {
        if values.iter().all(|value| options.contains(value)) {
            Ok(())
        } else {
            Err(Error::NotAnOption {
                prompt: self.prompt.clone(),
                options: options.to_vec(),
            })
        }
    }
}

fn valid_options(options: &[String]) -> Result<Vec<String>> {
    let options = options
        .iter()
        .map(|option| text::required_up_to(option, "Option", MAX_OPTION_LENGTH))
        .collect::<Result<Vec<_>>>()?;
    if !(2..=MAX_OPTIONS).contains(&options.len()) {
        return Err(Error::OptionCount);
    }
    let mut distinct = options.clone();
    distinct.sort();
    distinct.dedup();
    if distinct.len() != options.len() {
        return Err(Error::DuplicateOptions);
    }
    Ok(options)
}
